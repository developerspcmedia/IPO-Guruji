import { describe, expect, it } from "vitest";
import type { SyncStore } from "../src/firestore.js";
import {
  applyRegistrarOverrides,
  canonicalizeOverridesOnLoad,
  mergeIpoCatalog
} from "../src/merge.js";
import { canonicalComparisonName } from "../src/normalize.js";
import { parseHtmlCatalogTables } from "../src/parsers/htmlTables.js";
import {
  detectRegistrar,
  isBlockedRegistrarUrl,
  REGISTRARS,
  registrarFromUrl
} from "../src/registrars.js";
import { runSyncPipeline } from "../src/syncRunner.js";
import type {
  IpoBundleItem,
  IpoLiveBundleDoc,
  IpoLiveMetaDoc,
  IpoOverrideRecord,
  RawIpoRecord
} from "../src/types.js";

const NOW_MS = Date.parse("2026-11-26T05:00:00Z"); // 10:30 AM IST

class InMemoryOverrideStore implements SyncStore {
  bundle: IpoLiveBundleDoc | null = null;
  meta: IpoLiveMetaDoc | null = null;
  overrides: IpoOverrideRecord[] = [];
  bundleWrites = 0;

  async readBundle(): Promise<IpoLiveBundleDoc | null> {
    return this.bundle ? structuredClone(this.bundle) : null;
  }

  async readMeta(): Promise<IpoLiveMetaDoc | null> {
    return this.meta ? structuredClone(this.meta) : null;
  }

  async readOverrides(): Promise<IpoOverrideRecord[]> {
    return structuredClone(this.overrides);
  }

  async writeBundle(doc: Omit<IpoLiveBundleDoc, "updatedAt">): Promise<void> {
    this.bundleWrites += 1;
    this.bundle = { ...structuredClone(doc), updatedAt: "SERVER_TS" };
  }

  async writeMeta(doc: Omit<IpoLiveMetaDoc, "updatedAt">): Promise<void> {
    this.meta = {
      ...(this.meta ?? {}),
      ...structuredClone(doc),
      updatedAt: "SERVER_TS"
    } as IpoLiveMetaDoc;
  }
}

describe("Registrar map, detectRegistrar, and registrarFromUrl", () => {
  it("contains all 7 Indian IPO registrars with exact portal URLs", () => {
    expect(REGISTRARS.map((r) => [r.name, r.portalUrl])).toEqual([
      ["Link Intime (MUFG)", "https://in.mpms.mufg.com/Initial_Offer/public-issues.html"],
      ["KFin Technologies", "https://kosmic.kfintech.com/ipostatus/"],
      ["Bigshare Services", "https://ipo.bigshareonline.com/IPO_Status.html"],
      ["Skyline Financial", "https://www.skylinerta.com/ipo.php"],
      ["Maashitla Securities", "https://maashitla.com/allotment-status/public-issues"],
      ["Cameo Corporate", "https://ipo.cameoindia.com/"],
      ["Purva Sharegistry", "https://www.purvashare.com/investor-service/ipo-query"]
    ]);
  });

  it('detectRegistrar finds "Link Intime" and "MUFG" text case-insensitively on word boundaries', () => {
    const fromLinkIntime = detectRegistrar("Registrar: Link Intime India Pvt. Ltd.");
    expect(fromLinkIntime).not.toBeNull();
    expect(fromLinkIntime?.name).toBe("Link Intime (MUFG)");
    expect(fromLinkIntime?.portalUrl).toBe(
      "https://in.mpms.mufg.com/Initial_Offer/public-issues.html"
    );

    const fromMufg = detectRegistrar("MUFG Intime India Private Limited");
    expect(fromMufg).not.toBeNull();
    expect(fromMufg?.name).toBe("Link Intime (MUFG)");
    expect(fromMufg?.portalUrl).toBe(
      "https://in.mpms.mufg.com/Initial_Offer/public-issues.html"
    );

    const fromDomainAlias = detectRegistrar("Check status on in.mpms.mufg portal");
    expect(fromDomainAlias?.name).toBe("Link Intime (MUFG)");

    // Partial word without word boundary must NOT match
    expect(detectRegistrar("AMUFG Holdings Ltd")).toBeNull();
    expect(detectRegistrar("KFinancials Corp")).toBeNull();
  });

  it("detectRegistrar returns null for a company name alone", () => {
    expect(detectRegistrar("Acme Solar Holdings Limited")).toBeNull();
    expect(detectRegistrar("Tata Technologies Ltd")).toBeNull();
    expect(detectRegistrar("Skyline Builders & Developers Ltd")).toBeNull();
    expect(detectRegistrar("Purva Housing Finance Ltd")).toBeNull();
    expect(detectRegistrar("")).toBeNull();
  });

  it("registrarFromUrl matches exact portalUrl host and rejects unrelated or aggregator URLs", () => {
    expect(
      registrarFromUrl("https://in.mpms.mufg.com/Initial_Offer/public-issues.html")?.name
    ).toBe("Link Intime (MUFG)");
    expect(registrarFromUrl("https://kosmic.kfintech.com/ipostatus/?ipo=123")?.name).toBe(
      "KFin Technologies"
    );
    expect(registrarFromUrl("https://ipo.bigshareonline.com/IPO_Status.html")?.name).toBe(
      "Bigshare Services"
    );
    expect(registrarFromUrl("https://www.skylinerta.com/ipo.php")?.name).toBe("Skyline Financial");
    expect(registrarFromUrl("https://maashitla.com/allotment-status/public-issues")?.name).toBe(
      "Maashitla Securities"
    );
    expect(registrarFromUrl("https://ipo.cameoindia.com/")?.name).toBe("Cameo Corporate");
    expect(registrarFromUrl("https://www.purvashare.com/investor-service/ipo-query")?.name).toBe(
      "Purva Sharegistry"
    );

    // Non-matching host / aggregator URLs / invalid URLs return null
    expect(registrarFromUrl("https://ris.kfintech.com/")).toBeNull();
    expect(registrarFromUrl("https://www.chittorgarh.com/registrar/link-intime/")).toBeNull();
    expect(registrarFromUrl("https://www.investorgain.com/ipo/acme/")).toBeNull();
    expect(registrarFromUrl("https://ipowatch.in/acme-ipo/")).toBeNull();
    expect(registrarFromUrl("not-a-url")).toBeNull();
  });

  it("isBlockedRegistrarUrl blocks chittorgarh.com, investorgain.com, and ipowatch.in", () => {
    expect(isBlockedRegistrarUrl("https://www.chittorgarh.com/ipo/test/")).toBe(true);
    expect(isBlockedRegistrarUrl("https://chittorgarh.com/registrar/1")).toBe(true);
    expect(isBlockedRegistrarUrl("https://www.investorgain.com/report/331/")).toBe(true);
    expect(isBlockedRegistrarUrl("https://ipowatch.in/upcoming-ipo-list/")).toBe(true);
    expect(isBlockedRegistrarUrl("https://in.mpms.mufg.com/Initial_Offer/public-issues.html")).toBe(
      false
    );
  });
});

describe("Registrar merge, ipo_overrides precedence, blocked URLs, and registrar_summary logging", () => {
  it("never writes a chittorgarh, investorgain, or ipowatch URL as registrarUrl", () => {
    const html = `
      <table>
        <thead>
          <tr>
            <th>Company Name</th>
            <th>IPO Dates</th>
            <th>Price Band</th>
            <th>Lot Size</th>
            <th>Registrar</th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td>Acme Solar Ltd</td>
            <td>25-27 Nov 2026</td>
            <td>₹100 - ₹110</td>
            <td>100</td>
            <td><a href="https://www.chittorgarh.com/registrar/unknown-reg/99/">Unknown Local Registrar</a></td>
          </tr>
        </tbody>
      </table>
    `;
    const parsed = parseHtmlCatalogTables(html, "generic_catalog", "MAINBOARD", NOW_MS);
    expect(parsed).toHaveLength(1);
    expect(parsed[0].registrarUrl).toBeUndefined();

    // Even if a RawIpoRecord directly carries a chittorgarh/investorgain/ipowatch registrarUrl
    const rawRecords: RawIpoRecord[] = [
      {
        companyName: "Chitto Link Co Ltd",
        boardType: "MAINBOARD",
        source: "nse_current",
        isAuthoritative: true,
        openDate: "25 Nov 2026",
        closeDate: "27 Nov 2026",
        priceLow: 100,
        priceHigh: 110,
        lotSize: 100,
        registrarName: "MUFG Intime India Pvt Ltd",
        registrarUrl: "https://www.chittorgarh.com/registrar/link-intime/"
      },
      {
        companyName: "Blocked Only Co Ltd",
        boardType: "MAINBOARD",
        source: "nse_current",
        isAuthoritative: true,
        openDate: "25 Nov 2026",
        closeDate: "27 Nov 2026",
        priceLow: 200,
        priceHigh: 210,
        lotSize: 70,
        registrarName: "Some Unknown Agent",
        registrarUrl: "https://www.chittorgarh.com/registrar/something/"
      },
      {
        companyName: "InvestorGain Url Co Ltd",
        boardType: "MAINBOARD",
        source: "nse_current",
        isAuthoritative: true,
        openDate: "25 Nov 2026",
        closeDate: "27 Nov 2026",
        priceLow: 300,
        priceHigh: 310,
        lotSize: 45,
        registrarUrl: "https://www.investorgain.com/ipo/123/"
      },
      {
        companyName: "IpoWatch Url Co Ltd",
        boardType: "MAINBOARD",
        source: "nse_current",
        isAuthoritative: true,
        openDate: "25 Nov 2026",
        closeDate: "27 Nov 2026",
        priceLow: 150,
        priceHigh: 160,
        lotSize: 90,
        registrarUrl: "https://ipowatch.in/some-ipo/"
      }
    ];

    const merged = mergeIpoCatalog([], rawRecords, [], NOW_MS);
    const chittoLink = merged.find((i) => i.companyName === "Chitto Link Co Ltd")!;
    // Name detected MUFG -> writes canonical map pair (NOT chittorgarh URL!)
    expect(chittoLink.registrarName).toBe("Link Intime (MUFG)");
    expect(chittoLink.registrarUrl).toBe(
      "https://in.mpms.mufg.com/Initial_Offer/public-issues.html"
    );

    for (const company of ["Blocked Only Co Ltd", "InvestorGain Url Co Ltd", "IpoWatch Url Co Ltd"]) {
      const item = merged.find((i) => i.companyName === company)!;
      expect(item.registrarName).toBe("");
      expect(item.registrarUrl).toBe("");
    }
  });

  it("writes registrarName and registrarUrl as empty when no registrar is detected and never guesses from company name", () => {
    const rawRecords: RawIpoRecord[] = [
      {
        // Even if the company name contains a word like "Link Intime" or "MUFG", never guess from companyName!
        companyName: "MUFG Partner Logistics Ltd",
        boardType: "MAINBOARD",
        source: "nse_current",
        isAuthoritative: true,
        openDate: "25 Nov 2026",
        closeDate: "27 Nov 2026",
        priceLow: 100,
        priceHigh: 110,
        lotSize: 100
      }
    ];

    const merged = mergeIpoCatalog([], rawRecords, [], NOW_MS);
    expect(merged).toHaveLength(1);
    expect(merged[0].registrarName).toBe("");
    expect(merged[0].registrarUrl).toBe("");
  });

  it("keeps an admin-set registrarUrl from ipo_overrides when detection is empty (overrides always win)", async () => {
    const store = new InMemoryOverrideStore();
    store.overrides = [
      {
        id: "acme-solar-mainboard",
        targetIpoId: "acme-solar-mainboard",
        normalizedKey: "acme solar",
        companyName: "Acme Solar Ltd",
        published: true,
        registrarName: "Cameo Corporate",
        registrarUrl: "https://ipo.cameoindia.com/"
      },
      {
        id: "admin-custom-url",
        targetIpoId: "beta-tech-mainboard",
        normalizedKey: "beta tech",
        companyName: "Beta Tech Ltd",
        published: true,
        registrarUrl: "https://www.purvashare.com/investor-service/ipo-query"
      }
    ];

    const logs: string[] = [];
    const summary = await runSyncPipeline({
      store,
      runMode: "catalog",
      nowMs: NOW_MS,
      log: (line) => logs.push(line),
      fetchSources: async () => [
        {
          sourceName: "nse_current",
          kind: "catalog",
          ok: true,
          ipoRecords: [
            {
              companyName: "Acme Solar Ltd",
              boardType: "MAINBOARD",
              source: "nse_current",
              isAuthoritative: true,
              openDate: "25 Nov 2026",
              closeDate: "27 Nov 2026",
              priceLow: 275,
              priceHigh: 289,
              lotSize: 51
              // No registrar detected!
            },
            {
              companyName: "Beta Tech Ltd",
              boardType: "MAINBOARD",
              source: "nse_current",
              isAuthoritative: true,
              openDate: "25 Nov 2026",
              closeDate: "27 Nov 2026",
              priceLow: 100,
              priceHigh: 110,
              lotSize: 100,
              // Even if source mentions Link Intime, admin override must win!
              registrarName: "Link Intime India Pvt Ltd"
            },
            {
              companyName: "Gamma Infra Ltd",
              boardType: "MAINBOARD",
              source: "nse_current",
              isAuthoritative: true,
              openDate: "25 Nov 2026",
              closeDate: "27 Nov 2026",
              priceLow: 150,
              priceHigh: 160,
              lotSize: 80
              // No registrar and no override
            }
          ],
          subscriptionRecords: []
        }
      ]
    });

    expect(summary.wroteBundle).toBe(true);
    const written = store.bundle?.ipos ?? [];
    const acme = written.find((i) => i.companyName === "Acme Solar Ltd")!;
    expect(acme.registrarName).toBe("Cameo Corporate");
    expect(acme.registrarUrl).toBe("https://ipo.cameoindia.com/");

    const beta = written.find((i) => i.companyName === "Beta Tech Ltd")!;
    expect(beta.registrarUrl).toBe("https://www.purvashare.com/investor-service/ipo-query");
    expect(beta.registrarName).toBe("Purva Sharegistry");

    const gamma = written.find((i) => i.companyName === "Gamma Infra Ltd")!;
    expect(gamma.registrarName).toBe("");
    expect(gamma.registrarUrl).toBe("");

    // Verify ONE registrar_summary event was logged with accurate counts & missing company names
    const regSummaries = logs
      .map((line) => {
        try {
          return JSON.parse(line) as Record<string, unknown>;
        } catch {
          return null;
        }
      })
      .filter((obj): obj is Record<string, unknown> => obj?.event === "registrar_summary");

    expect(regSummaries).toHaveLength(1);
    expect(regSummaries[0]).toEqual({
      event: "registrar_summary",
      resolvedCount: 2,
      missingCompanies: ["Gamma Infra Ltd"]
    });
  });

  it("caps registrar_summary missingCompanies at 30 entries and never writes blocked override URLs", async () => {
    const blockedOverrideItems: IpoBundleItem[] = [
      {
        id: "blocked-ov-mainboard",
        companyName: "Blocked Ov Ltd",
        normalizedKey: "blocked ov",
        boardType: "MAINBOARD",
        status: "LIVE",
        openDate: "25 Nov 2026",
        closeDate: "27 Nov 2026",
        allotmentDate: "",
        listingDate: "",
        priceLow: 100,
        priceHigh: 110,
        lotSize: 100,
        issueSizeCr: 100,
        qibSubX: null,
        bNiiSubX: null,
        sNiiSubX: null,
        niiSubX: null,
        retailSubX: null,
        employeeSubX: null,
        totalSubX: null,
        subUpdatedAtMs: null,
        registrarName: "",
        registrarUrl: "",
        sources: ["nse_current"]
      }
    ];

    const out = applyRegistrarOverrides(blockedOverrideItems, [
      {
        id: "blocked-ov-mainboard",
        targetIpoId: "blocked-ov-mainboard",
        registrarUrl: "https://www.chittorgarh.com/registrar/bad/"
      }
    ]);
    expect(out[0].registrarUrl).toBe("");

    // Verify registrar_summary caps missingCompanies at 30 when >30 IPOs lack a registrar
    const store = new InMemoryOverrideStore();
    const logs: string[] = [];
    const manyRecords: RawIpoRecord[] = Array.from({ length: 35 }, (_, idx) => ({
      companyName: `Missing Reg Company ${String(idx + 1).padStart(2, "0")} Ltd`,
      boardType: "MAINBOARD" as const,
      source: "nse_current",
      isAuthoritative: true,
      openDate: "25 Nov 2026",
      closeDate: "27 Nov 2026",
      priceLow: 100,
      priceHigh: 110,
      lotSize: 100
    }));

    await runSyncPipeline({
      store,
      runMode: "catalog",
      nowMs: NOW_MS,
      maxIposActive: 40,
      log: (line) => logs.push(line),
      fetchSources: async () => [
        {
          sourceName: "nse_current",
          kind: "catalog",
          ok: true,
          ipoRecords: manyRecords,
          subscriptionRecords: []
        }
      ]
    });

    const regSummaries = logs
      .map((line) => {
        try {
          return JSON.parse(line) as Record<string, unknown>;
        } catch {
          return null;
        }
      })
      .filter((obj): obj is Record<string, unknown> => obj?.event === "registrar_summary");

    expect(regSummaries).toHaveLength(1);
    expect(regSummaries[0].resolvedCount).toBe(0);
    expect(Array.isArray(regSummaries[0].missingCompanies)).toBe(true);
    expect((regSummaries[0].missingCompanies as string[]).length).toBe(30);
  });

  it('canonicalizes human company name override keys on load so "Foodlink F&B Holdings" matches "Foodlink F&B Holdings (India) Limited"', async () => {
    expect(canonicalComparisonName("Foodlink F&B Holdings")).toBe(
      canonicalComparisonName("Foodlink F&B Holdings (India) Limited")
    );

    const humanKeyOverride: IpoOverrideRecord = {
      id: "Foodlink F&B Holdings",
      published: true,
      registrarName: "KFin Technologies",
      registrarUrl: "https://kosmic.kfintech.com/ipostatus/"
    };

    const canonicalized = canonicalizeOverridesOnLoad([humanKeyOverride]);
    expect(canonicalized[0].canonicalKey).toBe(
      canonicalComparisonName("Foodlink F&B Holdings (India) Limited")
    );

    const directItems: IpoBundleItem[] = [
      {
        id: "foodlink-fb-holdings-india-mainboard",
        companyName: "Foodlink F&B Holdings (India) Limited",
        normalizedKey: "foodlink fb holdings india",
        boardType: "MAINBOARD",
        status: "LIVE",
        openDate: "25 Nov 2026",
        closeDate: "27 Nov 2026",
        allotmentDate: "",
        listingDate: "",
        priceLow: 100,
        priceHigh: 110,
        lotSize: 100,
        issueSizeCr: 500,
        qibSubX: null,
        bNiiSubX: null,
        sNiiSubX: null,
        niiSubX: null,
        retailSubX: null,
        employeeSubX: null,
        totalSubX: null,
        subUpdatedAtMs: null,
        registrarName: "",
        registrarUrl: "",
        sources: ["nse_current"]
      }
    ];

    const overridden = applyRegistrarOverrides(directItems, [humanKeyOverride]);
    expect(overridden[0].registrarName).toBe("KFin Technologies");
    expect(overridden[0].registrarUrl).toBe("https://kosmic.kfintech.com/ipostatus/");

    // End-to-end through runSyncPipeline when override key is only the human name
    const store = new InMemoryOverrideStore();
    store.overrides = [humanKeyOverride];

    const logs: string[] = [];
    const summary = await runSyncPipeline({
      store,
      runMode: "catalog",
      nowMs: NOW_MS,
      log: (line) => logs.push(line),
      fetchSources: async () => [
        {
          sourceName: "nse_current",
          kind: "catalog",
          ok: true,
          ipoRecords: [
            {
              companyName: "Foodlink F&B Holdings (India) Limited",
              boardType: "MAINBOARD",
              source: "nse_current",
              isAuthoritative: true,
              openDate: "25 Nov 2026",
              closeDate: "27 Nov 2026",
              priceLow: 100,
              priceHigh: 110,
              lotSize: 100
            }
          ],
          subscriptionRecords: []
        }
      ]
    });

    expect(summary.wroteBundle).toBe(true);
    const foodlink = store.bundle?.ipos.find(
      (i) => i.companyName === "Foodlink F&B Holdings (India) Limited"
    );
    expect(foodlink).toBeDefined();
    expect(foodlink?.registrarName).toBe("KFin Technologies");
    expect(foodlink?.registrarUrl).toBe("https://kosmic.kfintech.com/ipostatus/");

    const regSummary = logs
      .map((line) => {
        try {
          return JSON.parse(line) as Record<string, unknown>;
        } catch {
          return null;
        }
      })
      .find((obj) => obj?.event === "registrar_summary");
    expect(regSummary).toEqual({
      event: "registrar_summary",
      resolvedCount: 1,
      missingCompanies: []
    });
  });
});
