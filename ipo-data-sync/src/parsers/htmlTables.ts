import * as cheerio from "cheerio";
import {
  DAY_MS,
  normalizeDateAfterAnchor,
  normalizeDateString,
  parseDateRange,
  parseFlexibleDateMs,
  parseOrdinalIstTimestampMs,
  splitConcatenatedSubTotalAndTimestamp,
  startOfIstDayMs
} from "../dates.js";
import {
  cleanCompanyName,
  decodeCfEmail,
  detectBoardType,
  detectExplicitBoardType,
  hasUncleanNameArtifacts,
  inferBoardTypeFromMinApplication,
  isPlaceholderCompanyName,
  isWithdrawnOrCancelled,
  normalizeCompanyKey,
  parseInvestorGainNameBadge
} from "../normalize.js";
import type {
  BoardType,
  BoardTypeConfidence,
  IpoStatus,
  RawIpoRecord,
  RawSubscriptionRecord,
  SubscriptionColumnsDebugInfo,
  SubscriptionDebugRow
} from "../types.js";
import {
  parseInteger,
  parseIssueSizeCr,
  parseLotSize,
  parsePriceBand,
  parseSubscriptionX,
  sanitizeHttpUrl
} from "./helpers.js";

export const RECENT_LISTING_FILTER_DAYS = 14;

const SORT_GLYPHS_REGEX = /[\u2190-\u21FF\u25B2-\u25BC\u25C0\u25B6\u25C4\u25BA\u2B05-\u2B07]+/g;

function normalizeHeader(text: string): string {
  return text
    .replace(SORT_GLYPHS_REGEX, " ")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

/**
 * Normalizes a subscription table header per specification:
 * strips every character that is not a letter or digit (`[^A-Za-z0-9]`) and uppercases it.
 */
export function normalizeSubscriptionHeader(text: string): string {
  return text.replace(/[^A-Za-z0-9]+/g, "").toUpperCase();
}

/**
 * Reads all nested text nodes inside a table cell while decoding any Cloudflare
 * `<a class="__cf_email__" data-cfemail="...">` elements into plaintext (e.g. "L@134").
 */
function extractCellTextWithCfEmail($: cheerio.CheerioAPI, cellEl: any): string {
  const $clone = $(cellEl).clone();
  const selfHex = $clone.attr("data-cfemail");
  if (selfHex) {
    const decoded = decodeCfEmail(selfHex);
    if (decoded !== null) {
      return decoded.replace(/\u00a0/g, " ").replace(/\s+/g, " ").trim();
    }
  }
  $clone.find("[data-cfemail]").each((_, el) => {
    const hex = $(el).attr("data-cfemail");
    const decoded = decodeCfEmail(hex);
    if (decoded !== null) {
      $(el).replaceWith(decoded);
    }
  });
  $clone.find("br").replaceWith(" ");
  return $clone.text().replace(/\u00a0/g, " ").replace(/\s+/g, " ").trim();
}

function mapStatusHint(raw: string): IpoStatus | undefined {
  const s = raw.toLowerCase().trim();
  if (!s) return undefined;
  if (s.includes("open") || s.includes("live")) return "LIVE";
  if (s.includes("pre")) return "PRE_APPLY";
  if (s.includes("upcoming") || s.includes("announce")) return "UPCOMING";
  if (s.includes("close") || s.includes("list") || s.includes("allot")) return "CLOSED";
  return undefined;
}

function parseUpdatedTimestampMs(raw: string, nowMs: number): number {
  const trimmed = raw.replace(/\s+/g, " ").trim();
  if (!trimmed) return nowMs;
  const dateMs = parseFlexibleDateMs(trimmed, nowMs);
  if (dateMs === null) return nowMs;

  const timeMatch = trimmed.match(/(\d{1,2}):(\d{2})(?:\s*(AM|PM))?/i);
  if (timeMatch) {
    let hours = Number(timeMatch[1]);
    const minutes = Number(timeMatch[2]);
    const ampm = timeMatch[3]?.toUpperCase();
    if (ampm === "PM" && hours < 12) hours += 12;
    if (ampm === "AM" && hours === 12) hours = 0;
    return dateMs + (hours * 60 + minutes) * 60 * 1000;
  }

  // Date-only "Last Updated": if it is today in IST, keep current nowMs; otherwise use that date's IST start
  const todayStart = startOfIstDayMs(nowMs);
  return dateMs < todayStart ? dateMs : nowMs;
}

function extractTableStructure(
  $: cheerio.CheerioAPI,
  $table: cheerio.Cheerio<any>
): { headers: string[]; bodyRows: any[] } | null {
  const rows = $table.find("tr").toArray();
  if (rows.length < 2) return null;

  let headerRowIndex = 0;
  let headers: string[] = [];

  const theadCells = $table.find("thead tr").first().find("th, td").toArray();
  if (theadCells.length >= 2) {
    headers = theadCells.map((el) => $(el).text().replace(/\s+/g, " ").trim());
    headerRowIndex = $table.find("thead tr").length;
  } else {
    for (let i = 0; i < Math.min(rows.length, 3); i++) {
      const cells = $(rows[i]).find("th, td").toArray();
      if (cells.length >= 2) {
        headers = cells.map((el) => $(el).text().replace(/\s+/g, " ").trim());
        headerRowIndex = i + 1;
        break;
      }
    }
  }

  if (headers.length < 2) return null;

  const bodyRows =
    $table.find("tbody tr").length > 0
      ? $table.find("tbody tr").toArray()
      : rows.slice(headerRowIndex);

  return { headers, bodyRows };
}

/**
 * Returns true ONLY if the HTML contains at least one <table> element.
 * Used to guarantee Gemini fallback is never called on Next.js/shell pages with zero tables.
 */
export function hasHtmlTable(html: string): boolean {
  if (!html.trim()) return false;
  const $ = cheerio.load(html);
  return $("table").length > 0;
}

/**
 * A) IPOWatch Upcoming: https://ipowatch.in/upcoming-ipo-list/
 * Two <table>s with header:
 *   Company | Dates | Price Band | Min Lot | Subscription | Status | Action
 * Example:
 *   "Matangi Rubber | 1 Dec 2026 – 3 Dec 2026 | ₹163.00 - ₹172.00 | 87 | — | Upcoming | —"
 */
export function parseIpoWatchUpcomingHtml(
  html: string,
  sourceName: string = "ipowatch_upcoming",
  nowMs: number = Date.now()
): { ipoRecords: RawIpoRecord[]; subscriptionRecords: RawSubscriptionRecord[] } {
  if (!html.trim()) return { ipoRecords: [], subscriptionRecords: [] };
  const $ = cheerio.load(html);

  const ipoRecords: RawIpoRecord[] = [];
  const subscriptionRecords: RawSubscriptionRecord[] = [];

  let tableIdx = 0;

  // NEVER inspect page headings (<h1>..<h6>) for boardType: page titles often contain both
  // "Mainboard" and "SME" and misclassify Mainboard IPOs as SME.
  $("table").each((_, el) => {
    const currentTableIdx = tableIdx;
    tableIdx += 1;

    const $table = $(el);
    const structure = extractTableStructure($, $table);
    if (!structure) return;

    const { headers, bodyRows } = structure;
    const normHeaders = headers.map(normalizeHeader);

    const colCompany = normHeaders.findIndex(
      (h) => h.includes("company") || h === "ipo" || h === "ipo name" || h === "name"
    );
    const colDates = normHeaders.findIndex(
      (h) => h === "dates" || h === "date" || h.includes("ipo date") || h.includes("issue date")
    );
    const colPrice = normHeaders.findIndex((h) => h.includes("price") || h.includes("band"));
    const colLot = normHeaders.findIndex((h) => h.includes("lot") || h.includes("min qty"));
    const colSub = normHeaders.findIndex((h) => h.includes("sub"));
    const colStatus = normHeaders.findIndex((h) => h.includes("status"));

    if (colCompany === -1 || (colDates === -1 && colPrice === -1)) return;

    for (const rowEl of bodyRows) {
      const cells = $(rowEl).find("td").toArray();
      if (cells.length < 2 || colCompany >= cells.length) continue;

      const rawName = $(cells[colCompany]).text().replace(/\s+/g, " ").trim();
      const companyName = cleanCompanyName(rawName);
      if (isPlaceholderCompanyName(companyName)) continue;

      const datesCell =
        colDates !== -1 && colDates < cells.length
          ? $(cells[colDates]).text().replace(/\s+/g, " ").trim()
          : "";
      const { openDate, closeDate } = parseDateRange(datesCell, nowMs);

      const priceCell =
        colPrice !== -1 && colPrice < cells.length
          ? $(cells[colPrice]).text().replace(/\s+/g, " ").trim()
          : "";
      const { priceLow, priceHigh } = parsePriceBand(priceCell);

      // Min Lot: a lot of 1 or "—" means unknown
      const lotCell =
        colLot !== -1 && colLot < cells.length
          ? $(cells[colLot]).text().replace(/\s+/g, " ").trim()
          : "";
      const lotSize = parseLotSize(lotCell, 2);

      // Board type trust order on IPOWatch upcoming:
      // 1. Explicit board marker in company name
      // 2. Check (c) minimum application = lotSize * priceHigh (<= 20,000 MAINBOARD, >= 80,000 SME)
      //    — overrides weak table-position hint (d). Skipped if lot is 1 or unknown.
      // 3. Weak hint (d): table 0 = MAINBOARD, table 1 = SME
      const explicitNameBoard = detectExplicitBoardType(rawName);
      const minAppBoard = inferBoardTypeFromMinApplication(lotSize, priceHigh);
      let boardType: BoardType;
      let boardTypeConfidence: BoardTypeConfidence;
      if (explicitNameBoard) {
        boardType = explicitNameBoard;
        boardTypeConfidence = "explicit";
      } else if (minAppBoard) {
        boardType = minAppBoard;
        boardTypeConfidence = "min_app";
      } else {
        boardType = currentTableIdx === 1 ? "SME" : "MAINBOARD";
        boardTypeConfidence = "weak_hint";
      }

      const statusCell =
        colStatus !== -1 && colStatus < cells.length
          ? $(cells[colStatus]).text().replace(/\s+/g, " ").trim()
          : "";
      const statusHint = mapStatusHint(statusCell);
      const isWithdrawn = isWithdrawnOrCancelled(rawName, statusCell) || undefined;

      ipoRecords.push({
        companyName,
        boardType,
        boardTypeConfidence,
        source: sourceName,
        isAuthoritative: false,
        isWithdrawn,
        statusHint,
        openDate,
        closeDate,
        priceLow,
        priceHigh,
        lotSize
      });

      // Subscription: "—" means unknown, NOT 0
      if (colSub !== -1 && colSub < cells.length) {
        const subCell = $(cells[colSub]).text().replace(/\s+/g, " ").trim();
        const totalSubX = parseSubscriptionX(subCell);
        if (totalSubX !== undefined) {
          subscriptionRecords.push({
            companyName,
            boardType,
            source: sourceName,
            isAuthoritative: false,
            totalSubX,
            subUpdatedAtMs: nowMs
          });
        }
      }
    }
  });

  return { ipoRecords, subscriptionRecords };
}

/**
 * InvestorGain Catalog HTML table (report 331):
 *   https://www.investorgain.com/report/live-ipo-gmp/331/
 * Reads official catalog metadata ONLY (dates, lot, price, issue size, subscription, and actual
 * listing price decoded from Cloudflare L@<price> when listed). Completely ignores any GMP column.
 */
export function parseInvestorGainCatalogHtml(
  html: string,
  sourceName: string = "investorgain_catalog",
  nowMs: number = Date.now(),
  log: (line: string) => void = console.log
): { ipoRecords: RawIpoRecord[]; subscriptionRecords: RawSubscriptionRecord[] } {
  if (!html.trim()) return { ipoRecords: [], subscriptionRecords: [] };
  const $ = cheerio.load(html);

  const ipoRecords: RawIpoRecord[] = [];
  const subscriptionRecords: RawSubscriptionRecord[] = [];

  $("table").each((_, tableEl) => {
    const $table = $(tableEl);
    const structure = extractTableStructure($, $table);
    if (!structure) return;

    const { headers, bodyRows } = structure;
    const normHeaders = headers.map(normalizeHeader);

    const colName = normHeaders.findIndex(
      (h) => h === "name" || h.includes("ipo name") || h.includes("company")
    );
    const colSub = normHeaders.findIndex((h) => h === "sub" || h.includes("sub"));
    const colPrice = normHeaders.findIndex(
      (h) => (h === "price" || h.startsWith("price ")) && !h.includes("list") && !h.includes("est")
    );
    const colSize = normHeaders.findIndex(
      (h) => h.includes("ipo size") || h.includes("issue size") || h === "size"
    );
    const colLot = normHeaders.findIndex((h) => h === "lot" || h.includes("lot"));
    const colOpen = normHeaders.findIndex((h) => h === "open" || h.includes("open"));
    const colClose = normHeaders.findIndex((h) => h === "close" || h.includes("close"));
    const colBoa = normHeaders.findIndex((h) => h.includes("boa") || h.includes("allot"));
    const colListing = normHeaders.findIndex(
      (h) => h === "listing" || (h.includes("listing") && !h.includes("gain") && !h.includes("price"))
    );
    const colUpdated = normHeaders.findIndex((h) => h.includes("updated"));

    if (colName === -1 || (colOpen === -1 && colClose === -1 && colPrice === -1)) return;

    for (const rowEl of bodyRows) {
      const cells = $(rowEl).find("td").toArray();
      if (cells.length < 3 || colName >= cells.length) continue;

      const rawNameCell = extractCellTextWithCfEmail($, cells[colName]);
      const {
        companyName,
        boardType: badgeBoard,
        listingPrice
      } = parseInvestorGainNameBadge(rawNameCell);
      if (hasUncleanNameArtifacts(companyName)) {
        log(
          JSON.stringify({
            event: "nameCleanupFailed",
            source: sourceName,
            rawName: sanitizeLogCellText(rawNameCell),
            cleanedName: sanitizeLogCellText(companyName)
          })
        );
        continue;
      }
      if (isPlaceholderCompanyName(companyName)) continue;

      // Trust tier (b): InvestorGain name badge (contains "SME" = SME, otherwise MAINBOARD)
      const boardType: BoardType = badgeBoard ?? (/\bsme\b/i.test(rawNameCell) ? "SME" : "MAINBOARD");
      const boardTypeConfidence: BoardTypeConfidence = "badge";

      const priceCell =
        colPrice !== -1 && colPrice < cells.length
          ? $(cells[colPrice]).text().replace(/\s+/g, " ").trim()
          : "";
      const { priceLow, priceHigh } = parsePriceBand(priceCell);

      const sizeCell =
        colSize !== -1 && colSize < cells.length
          ? $(cells[colSize]).text().replace(/\s+/g, " ").trim()
          : "";
      const issueSizeCr = parseIssueSizeCr(sizeCell);

      const lotCell =
        colLot !== -1 && colLot < cells.length
          ? $(cells[colLot]).text().replace(/\s+/g, " ").trim()
          : "";
      const lotSize = parseLotSize(lotCell, 1);

      const openCell =
        colOpen !== -1 && colOpen < cells.length
          ? $(cells[colOpen]).text().replace(/\s+/g, " ").trim()
          : "";
      const closeCell =
        colClose !== -1 && colClose < cells.length
          ? $(cells[colClose]).text().replace(/\s+/g, " ").trim()
          : "";
      const boaCell =
        colBoa !== -1 && colBoa < cells.length
          ? $(cells[colBoa]).text().replace(/\s+/g, " ").trim()
          : "";
      const listingCell =
        colListing !== -1 && colListing < cells.length
          ? $(cells[colListing]).text().replace(/\s+/g, " ").trim()
          : "";

      const openDate = normalizeDateString(openCell, nowMs);
      const openMs = openDate ? parseFlexibleDateMs(openDate, nowMs) : null;

      const closeDate = normalizeDateAfterAnchor(closeCell, openMs, nowMs);
      const closeMs = closeDate ? parseFlexibleDateMs(closeDate, nowMs) : null;

      const allotmentDate = normalizeDateAfterAnchor(boaCell, closeMs ?? openMs, nowMs);
      const allotMs = allotmentDate ? parseFlexibleDateMs(allotmentDate, nowMs) : null;

      const listingDate = normalizeDateAfterAnchor(
        listingCell,
        allotMs ?? closeMs ?? openMs,
        nowMs
      );

      const updatedCell =
        colUpdated !== -1 && colUpdated < cells.length
          ? $(cells[colUpdated]).text().replace(/\s+/g, " ").trim()
          : "";

      const isWithdrawn = isWithdrawnOrCancelled(rawNameCell) || undefined;

      ipoRecords.push({
        companyName,
        boardType,
        boardTypeConfidence,
        source: sourceName,
        isAuthoritative: false,
        isWithdrawn,
        openDate,
        closeDate,
        allotmentDate,
        listingDate,
        priceLow,
        priceHigh,
        ...(listingPrice !== undefined && listingPrice > 0 ? { listingPrice } : {}),
        lotSize,
        issueSizeCr
      });

      if (colSub !== -1 && colSub < cells.length) {
        const subCell = $(cells[colSub]).text().replace(/\s+/g, " ").trim();
        const totalSubX = parseSubscriptionX(subCell);
        if (totalSubX !== undefined) {
          subscriptionRecords.push({
            companyName,
            boardType,
            source: sourceName,
            isAuthoritative: false,
            totalSubX,
            subUpdatedAtMs: parseUpdatedTimestampMs(updatedCell, nowMs)
          });
        }
      }
    }
  });

  return { ipoRecords, subscriptionRecords };
}

interface GridCell {
  text: string;
  element: any | null;
}

function clampSpan(raw: string | undefined, max: number): number {
  if (!raw) return 1;
  const parsed = Number.parseInt(raw, 10);
  if (!Number.isFinite(parsed) || parsed < 1) return 1;
  return Math.min(parsed, max);
}

/**
 * Builds a normalized table grid expanding both `colspan` and `rowspan` attributes.
 * Header cells and body rows are expanded independently so column counts match visual layout.
 */
function buildExpandedTableGrid(
  $: cheerio.CheerioAPI,
  $table: cheerio.Cheerio<any>
): { headers: string[]; bodyGrid: GridCell[][] } | null {
  const allRows = $table.find("tr").toArray();
  if (allRows.length < 2) return null;

  let headerRowEl: any | null = null;
  let bodyRowEls: any[] = [];

  const theadRows = $table.find("thead tr").toArray();
  if (theadRows.length > 0) {
    headerRowEl = theadRows[0];
    const tbodyRows = $table.find("tbody tr").toArray();
    bodyRowEls = tbodyRows.length > 0 ? tbodyRows : allRows.slice(theadRows.length);
  } else {
    for (let i = 0; i < Math.min(allRows.length, 3); i++) {
      const cells = $(allRows[i]).children("th, td").toArray();
      if (cells.length >= 2) {
        headerRowEl = allRows[i];
        bodyRowEls = allRows.slice(i + 1);
        break;
      }
    }
  }

  if (!headerRowEl) return null;

  const headers: string[] = [];
  for (const cellEl of $(headerRowEl).children("th, td").toArray()) {
    const text = $(cellEl).text().replace(/\u00a0/g, " ").replace(/\s+/g, " ").trim();
    const colspan = clampSpan($(cellEl).attr("colspan"), 20);
    for (let c = 0; c < colspan; c++) {
      headers.push(c === 0 ? text : "");
    }
  }

  if (headers.length < 2) return null;

  const bodyGrid: GridCell[][] = [];
  const pendingRowSpans: Array<{ remaining: number; cell: GridCell } | undefined> = [];

  for (const rowEl of bodyRowEls) {
    const directCells = $(rowEl).children("td, th").toArray();
    if (directCells.length === 0) continue;

    const rowCells: GridCell[] = [];
    let col = 0;

    const consumePendingAtCol = (): void => {
      while (pendingRowSpans[col] && pendingRowSpans[col]!.remaining > 0) {
        const span = pendingRowSpans[col]!;
        rowCells.push(span.cell);
        span.remaining -= 1;
        if (span.remaining <= 0) {
          pendingRowSpans[col] = undefined;
        }
        col += 1;
      }
    };

    for (const cellEl of directCells) {
      consumePendingAtCol();

      const text = extractCellTextWithCfEmail($, cellEl);
      const colspan = clampSpan($(cellEl).attr("colspan"), 20);
      const rowspan = clampSpan($(cellEl).attr("rowspan"), 50);
      const primaryCell: GridCell = { text, element: cellEl };

      for (let c = 0; c < colspan; c++) {
        const slotCell: GridCell = c === 0 ? primaryCell : { text: "", element: null };
        rowCells.push(slotCell);
        if (rowspan > 1) {
          pendingRowSpans[col] = { remaining: rowspan - 1, cell: slotCell };
        }
        col += 1;
      }
    }

    // Drain any trailing active rowspans extending past the last explicit <td> in this row
    while (col < pendingRowSpans.length) {
      const span = pendingRowSpans[col];
      if (!span || span.remaining <= 0) break;
      rowCells.push(span.cell);
      span.remaining -= 1;
      if (span.remaining <= 0) {
        pendingRowSpans[col] = undefined;
      }
      col += 1;
    }

    if (rowCells.length > 0) {
      bodyGrid.push(rowCells);
    }
  }

  return { headers, bodyGrid };
}

/**
 * Extracts total subscription value and last-updated timestamp (IST) from InvestorGain's Total cell.
 * 1. Prefers reading DOM child text/element nodes separately (value first, timestamp in child element).
 * 2. Falls back to splitting concatenated text (e.g. "1.4927th Nov 17:55", "0.827th Nov 17:55")
 *    choosing the split whose day-of-month is within 4 days of today in IST.
 */
function parseInvestorGainTotalCell(
  $: cheerio.CheerioAPI,
  cell: GridCell,
  nowMs: number
): { totalSubX?: number; subUpdatedAtMs: number } {
  if (cell.element) {
    const contents = $(cell.element).contents().toArray();
    const segments: string[] = [];
    for (const node of contents) {
      const nodeAny = node as { type?: string; data?: string; tagName?: string };
      if (nodeAny.type === "text") {
        const t = (nodeAny.data ?? "").replace(/\u00a0/g, " ").replace(/\s+/g, " ").trim();
        if (t) segments.push(t);
      } else if (nodeAny.type === "tag") {
        if ((nodeAny.tagName ?? "").toLowerCase() === "br") continue;
        const t = $(node).text().replace(/\u00a0/g, " ").replace(/\s+/g, " ").trim();
        if (t) segments.push(t);
      }
    }

    if (segments.length >= 2) {
      const firstVal = parseSubscriptionX(segments[0]);
      const tsPart = segments.slice(1).join(" ").trim();
      const parsedTs = parseOrdinalIstTimestampMs(tsPart, nowMs);
      if (firstVal !== undefined && parsedTs !== null) {
        return { totalSubX: firstVal, subUpdatedAtMs: parsedTs };
      }
      if (firstVal === undefined && parsedTs !== null) {
        return { totalSubX: undefined, subUpdatedAtMs: parsedTs };
      }
    }
  }

  const split = splitConcatenatedSubTotalAndTimestamp(cell.text, nowMs);
  const totalSubX = parseSubscriptionX(split.valueText);
  return {
    totalSubX,
    subUpdatedAtMs: split.subUpdatedAtMs ?? nowMs
  };
}

function sanitizeLogCellText(raw: string, maxLen: number = 80): string {
  return raw
    .replace(/<[^>]*>/g, " ")
    .replace(/\u00a0/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maxLen);
}

/**
 * InvestorGain Live Subscription HTML page (with column-mapping debug metadata):
 *   https://www.investorgain.com/report/ipo-subscription-live/333/
 * Header:
 *   Name | Total | QIB | SHNI | BHNI | NII | RII | Anchor | IPO Size | IPO Price | P/E | Closing Date
 *
 * - Normalizes each header by removing every non-alphanumeric character (`[^A-Za-z0-9]`),
 *   uppercasing, and matching strictly via `startsWith`.
 * - Reads all nested text nodes (decoding Cloudflare `data-cfemail`) and expands `colspan`/`rowspan`.
 * - Drops any row whose cleaned name still contains unclean artifacts and logs `nameCleanupFailed`.
 * - If a row's cell count still does not match the header count, logs `rowShapeMismatch`
 *   with sanitized cell texts and sets ONLY `totalSubX` (never guessing category columns).
 */
export function parseInvestorGainSubscriptionHtmlWithDebug(
  html: string,
  sourceName: string = "investorgain_subscription",
  nowMs: number = Date.now(),
  log: (line: string) => void = console.log
): {
  records: RawSubscriptionRecord[];
  debug?: SubscriptionColumnsDebugInfo;
} {
  if (!html.trim()) return { records: [] };
  const $ = cheerio.load(html);
  const results: RawSubscriptionRecord[] = [];
  let debugInfo: SubscriptionColumnsDebugInfo | undefined;

  $("table").each((_, tableEl) => {
    const $table = $(tableEl);
    const grid = buildExpandedTableGrid($, $table);
    if (!grid) return;

    const { headers, bodyGrid } = grid;
    const normHeaders = headers.map(normalizeSubscriptionHeader);

    const colName = normHeaders.findIndex(
      (h) => h.startsWith("NAME") || h.startsWith("IPONAME") || h.startsWith("COMPANY")
    );
    const colTotal = normHeaders.findIndex((h) => h.startsWith("TOTAL"));
    const colQib = normHeaders.findIndex((h) => h.startsWith("QIB"));
    const colShni = normHeaders.findIndex((h) => h.startsWith("SHNI") || h.startsWith("SNII"));
    const colBhni = normHeaders.findIndex((h) => h.startsWith("BHNI") || h.startsWith("BNII"));
    const colNii = normHeaders.findIndex((h) => h.startsWith("NII"));
    const colRii = normHeaders.findIndex((h) => h.startsWith("RII") || h.startsWith("RETAIL"));
    const colAnchor = normHeaders.findIndex((h) => h.startsWith("ANCHOR"));
    const colIpoSize = normHeaders.findIndex(
      (h) => h.startsWith("IPOSIZE") || h.startsWith("ISSUESIZE")
    );
    const colIpoPrice = normHeaders.findIndex(
      (h) => h.startsWith("IPOPRICE") || h.startsWith("ISSUEPRICE") || h.startsWith("PRICE")
    );
    const colPe = normHeaders.findIndex((h) => h.startsWith("PE"));
    const colClosingDate = normHeaders.findIndex(
      (h) => h.startsWith("CLOSINGDATE") || h.startsWith("CLOSEDATE")
    );

    const expectedHeaderChecks: Array<[string, number]> = [
      ["NAME", colName],
      ["TOTAL", colTotal],
      ["QIB", colQib],
      ["SHNI", colShni],
      ["BHNI", colBhni],
      ["NII", colNii],
      ["RII", colRii],
      ["ANCHOR", colAnchor],
      ["IPOSIZE", colIpoSize],
      ["IPOPRICE", colIpoPrice],
      ["PE", colPe],
      ["CLOSINGDATE", colClosingDate]
    ];
    const missingHeaders = expectedHeaderChecks
      .filter(([, idx]) => idx === -1)
      .map(([name]) => name);

    // Qualify as subscription table when Name and Total exist
    if (colName === -1 || colTotal === -1) {
      return;
    }

    const debugRows: SubscriptionDebugRow[] = [];

    for (const rowCells of bodyGrid) {
      if (colName >= rowCells.length) continue;

      const rawNameCell = rowCells[colName].text;
      const { companyName, boardType: badgeBoard } = parseInvestorGainNameBadge(rawNameCell);
      if (hasUncleanNameArtifacts(companyName)) {
        log(
          JSON.stringify({
            event: "nameCleanupFailed",
            source: sourceName,
            rawName: sanitizeLogCellText(rawNameCell),
            cleanedName: sanitizeLogCellText(companyName)
          })
        );
        continue;
      }
      if (isPlaceholderCompanyName(companyName)) continue;

      const boardType: BoardType = badgeBoard ?? "MAINBOARD";
      const normalizedKey = normalizeCompanyKey(companyName);
      const truncatedRawCells = rowCells.map((c) => sanitizeLogCellText(c.text, 60));

      // Check row shape after colspan/rowspan expansion
      if (rowCells.length !== headers.length) {
        log(
          JSON.stringify({
            event: "rowShapeMismatch",
            source: sourceName,
            companyName,
            boardType,
            expectedCols: headers.length,
            actualCols: rowCells.length,
            cells: rowCells.map((c) => sanitizeLogCellText(c.text))
          })
        );

        if (colTotal < rowCells.length) {
          const { totalSubX, subUpdatedAtMs } = parseInvestorGainTotalCell(
            $,
            rowCells[colTotal],
            nowMs
          );
          debugRows.push({
            companyName,
            normalizedKey,
            boardType,
            rawCells: truncatedRawCells,
            parsed: { totalSubX }
          });
          if (totalSubX !== undefined) {
            results.push({
              companyName,
              boardType,
              source: sourceName,
              isAuthoritative: false,
              totalSubX,
              subUpdatedAtMs
            });
          }
        }
        continue;
      }

      const { totalSubX, subUpdatedAtMs } = parseInvestorGainTotalCell(
        $,
        rowCells[colTotal],
        nowMs
      );

      const readSubCol = (idx: number): number | undefined =>
        idx !== -1 && idx < rowCells.length ? parseSubscriptionX(rowCells[idx].text) : undefined;

      const qibSubX = readSubCol(colQib);
      const sNiiSubX = readSubCol(colShni);
      const bNiiSubX = readSubCol(colBhni);
      const niiSubX = readSubCol(colNii);
      const retailSubX = readSubCol(colRii);

      const issueSizeCr =
        colIpoSize !== -1 && colIpoSize < rowCells.length
          ? parseIssueSizeCr(rowCells[colIpoSize].text)
          : undefined;
      const priceHigh =
        colIpoPrice !== -1 && colIpoPrice < rowCells.length
          ? parsePriceBand(rowCells[colIpoPrice].text).priceHigh
          : undefined;
      const closeDate =
        colClosingDate !== -1 && colClosingDate < rowCells.length
          ? normalizeDateString(rowCells[colClosingDate].text, nowMs)
          : undefined;

      debugRows.push({
        companyName,
        normalizedKey,
        boardType,
        rawCells: truncatedRawCells,
        parsed: {
          totalSubX,
          qibSubX,
          sNiiSubX,
          bNiiSubX,
          niiSubX,
          retailSubX,
          issueSizeCr,
          priceHigh,
          closeDate
        }
      });

      if (
        totalSubX === undefined &&
        qibSubX === undefined &&
        sNiiSubX === undefined &&
        bNiiSubX === undefined &&
        niiSubX === undefined &&
        retailSubX === undefined
      ) {
        continue;
      }

      results.push({
        companyName,
        boardType,
        source: sourceName,
        isAuthoritative: false,
        totalSubX,
        qibSubX,
        sNiiSubX,
        bNiiSubX,
        niiSubX,
        retailSubX,
        issueSizeCr,
        priceHigh,
        closeDate,
        subUpdatedAtMs
      });
    }

    if (!debugInfo) {
      debugInfo = {
        source: sourceName,
        normalizedHeaders: normHeaders,
        missingHeaders,
        rows: debugRows
      };
    }
  });

  return { records: results, debug: debugInfo };
}

export function parseInvestorGainSubscriptionHtml(
  html: string,
  sourceName: string = "investorgain_subscription",
  nowMs: number = Date.now(),
  log: (line: string) => void = console.log
): RawSubscriptionRecord[] {
  return parseInvestorGainSubscriptionHtmlWithDebug(html, sourceName, nowMs, log).records;
}

interface TableColumnMap {
  name: number;
  category: number;
  openDate: number;
  closeDate: number;
  dateRange: number;
  allotmentDate: number;
  listingDate: number;
  price: number;
  lotSize: number;
  issueSize: number;
  registrar: number;
  status: number;
}

function mapIpoColumns(headers: string[]): TableColumnMap {
  const map: TableColumnMap = {
    name: -1,
    category: -1,
    openDate: -1,
    closeDate: -1,
    dateRange: -1,
    allotmentDate: -1,
    listingDate: -1,
    price: -1,
    lotSize: -1,
    issueSize: -1,
    registrar: -1,
    status: -1
  };

  headers.forEach((raw, idx) => {
    const h = normalizeHeader(raw);
    if (map.name === -1 && (h.includes("company") || h.includes("issuer") || h === "ipo" || h === "ipo name" || h === "name" || h.includes("stock"))) {
      map.name = idx;
    } else if (map.category === -1 && (h.includes("category") || h.includes("board") || h.includes("exchange") || h === "type" || h.includes("segment"))) {
      map.category = idx;
    } else if (map.openDate === -1 && (h.includes("open") || h.includes("start date"))) {
      map.openDate = idx;
    } else if (map.closeDate === -1 && (h.includes("close") || h.includes("end date"))) {
      map.closeDate = idx;
    } else if (map.allotmentDate === -1 && (h.includes("allot") || h.includes("boa"))) {
      map.allotmentDate = idx;
    } else if (map.listingDate === -1 && (h.includes("listing") || h === "list date") && !h.includes("gain") && !h.includes("price") && !h.includes("est")) {
      map.listingDate = idx;
    } else if (map.dateRange === -1 && (h === "date" || h === "dates" || h.includes("ipo date") || h.includes("issue date"))) {
      map.dateRange = idx;
    } else if (map.price === -1 && (h.includes("price") || h.includes("band")) && !h.includes("listing") && !h.includes("list price") && !h.includes("est")) {
      map.price = idx;
    } else if (map.lotSize === -1 && (h.includes("lot") || h.includes("min qty") || h.includes("shares"))) {
      map.lotSize = idx;
    } else if (map.issueSize === -1 && (h.includes("issue size") || h.includes("ipo size") || h === "size")) {
      map.issueSize = idx;
    } else if (map.registrar === -1 && h.includes("registrar")) {
      map.registrar = idx;
    } else if (map.status === -1 && h.includes("status")) {
      map.status = idx;
    }
  });

  return map;
}

/**
 * Generic HTML table parser retained for generic/fallback HTML IPO tables.
 * Extracts official dates, price band, lot size, issue size, and registrar only (never GMP).
 */
export function parseHtmlCatalogTables(
  html: string,
  sourceName: string,
  defaultBoardType: BoardType = "MAINBOARD",
  nowMs: number = Date.now()
): RawIpoRecord[] {
  if (!html.trim()) return [];
  const $ = cheerio.load(html);
  const results: RawIpoRecord[] = [];

  $("table").each((_, tableEl) => {
    const $table = $(tableEl);
    const structure = extractTableStructure($, $table);
    if (!structure) return;

    const { headers, bodyRows } = structure;
    const cols = mapIpoColumns(headers);
    if (cols.name === -1) return;

    const hasUsefulColumn =
      cols.openDate !== -1 ||
      cols.closeDate !== -1 ||
      cols.dateRange !== -1 ||
      cols.listingDate !== -1 ||
      cols.price !== -1 ||
      cols.issueSize !== -1;
    if (!hasUsefulColumn) return;

    for (const rowEl of bodyRows) {
      const cells = $(rowEl).find("td").toArray();
      if (cells.length < 2 || cols.name >= cells.length) continue;

      const rawNameCell = $(cells[cols.name]).text().replace(/\s+/g, " ").trim();
      const companyName = cleanCompanyName(rawNameCell);
      if (isPlaceholderCompanyName(companyName)) continue;

      const categoryText =
        cols.category !== -1 && cols.category < cells.length
          ? $(cells[cols.category]).text().trim()
          : "";
      const boardType = detectBoardType(rawNameCell, categoryText, defaultBoardType);

      let openDate =
        cols.openDate !== -1 && cols.openDate < cells.length
          ? normalizeDateString($(cells[cols.openDate]).text().trim(), nowMs)
          : undefined;
      let closeDate =
        cols.closeDate !== -1 && cols.closeDate < cells.length
          ? normalizeDateString($(cells[cols.closeDate]).text().trim(), nowMs)
          : undefined;

      if ((!openDate || !closeDate) && cols.dateRange !== -1 && cols.dateRange < cells.length) {
        const parsedRange = parseDateRange($(cells[cols.dateRange]).text().trim(), nowMs);
        openDate = openDate ?? parsedRange.openDate;
        closeDate = closeDate ?? parsedRange.closeDate;
      }

      const allotmentDate =
        cols.allotmentDate !== -1 && cols.allotmentDate < cells.length
          ? normalizeDateString($(cells[cols.allotmentDate]).text().trim(), nowMs)
          : undefined;

      const listingDate =
        cols.listingDate !== -1 && cols.listingDate < cells.length
          ? normalizeDateString($(cells[cols.listingDate]).text().trim(), nowMs)
          : undefined;

      const priceBand =
        cols.price !== -1 && cols.price < cells.length
          ? parsePriceBand($(cells[cols.price]).text().trim())
          : {};

      const lotSize =
        cols.lotSize !== -1 && cols.lotSize < cells.length
          ? parseInteger($(cells[cols.lotSize]).text().trim())
          : undefined;

      const issueSizeCr =
        cols.issueSize !== -1 && cols.issueSize < cells.length
          ? parseIssueSizeCr($(cells[cols.issueSize]).text().trim())
          : undefined;

      let registrarName: string | undefined;
      let registrarUrl: string | undefined;
      if (cols.registrar !== -1 && cols.registrar < cells.length) {
        const $regCell = $(cells[cols.registrar]);
        const text = $regCell.text().replace(/\s+/g, " ").trim();
        if (text && !/^([\-–—]+|na|n\/a|tba)$/i.test(text)) {
          registrarName = text;
        }
        const href = $regCell.find("a").first().attr("href");
        registrarUrl = sanitizeHttpUrl(href);
      }

      const statusText =
        cols.status !== -1 && cols.status < cells.length
          ? $(cells[cols.status]).text().replace(/\s+/g, " ").trim()
          : "";
      const isWithdrawn = isWithdrawnOrCancelled(rawNameCell, statusText) || undefined;

      results.push({
        companyName,
        boardType,
        source: sourceName,
        isAuthoritative: false,
        isWithdrawn,
        statusHint: mapStatusHint(statusText),
        openDate,
        closeDate,
        allotmentDate,
        listingDate,
        priceLow: priceBand.priceLow,
        priceHigh: priceBand.priceHigh,
        lotSize,
        issueSizeCr,
        registrarName,
        registrarUrl
      });
    }
  });

  return results;
}

interface SubColumnMap {
  name: number;
  category: number;
  qib: number;
  bNii: number;
  sNii: number;
  niiFallback: number;
  retail: number;
  employee: number;
  total: number;
}

function mapSubColumns(headers: string[]): SubColumnMap {
  const map: SubColumnMap = {
    name: -1,
    category: -1,
    qib: -1,
    bNii: -1,
    sNii: -1,
    niiFallback: -1,
    retail: -1,
    employee: -1,
    total: -1
  };

  headers.forEach((raw, idx) => {
    const h = normalizeHeader(raw);
    if (map.name === -1 && (h.includes("company") || h.includes("ipo") || h === "name")) {
      map.name = idx;
    } else if (map.category === -1 && (h.includes("category") || h.includes("board") || h.includes("type"))) {
      map.category = idx;
    } else if (map.qib === -1 && h.includes("qib")) {
      map.qib = idx;
    } else if (map.bNii === -1 && (h.includes("bnii") || h.includes("b nii") || h.includes("b hni") || h.includes("bhni") || (h.includes("nii") && h.includes("10")))) {
      map.bNii = idx;
    } else if (map.sNii === -1 && (h.includes("snii") || h.includes("s nii") || h.includes("s hni") || h.includes("shni"))) {
      map.sNii = idx;
    } else if (map.niiFallback === -1 && (h === "nii" || h.includes("nii") || h.includes("hni"))) {
      map.niiFallback = idx;
    } else if (map.retail === -1 && (h.includes("retail") || h === "rii" || h.includes("riis"))) {
      map.retail = idx;
    } else if (map.employee === -1 && h.includes("emp")) {
      map.employee = idx;
    } else if (map.total === -1 && h.includes("total")) {
      map.total = idx;
    }
  });

  return map;
}

/**
 * Parses HTML subscription tables using cheerio.
 */
export function parseHtmlSubscriptionTables(
  html: string,
  sourceName: string,
  defaultBoardType: BoardType = "MAINBOARD",
  nowMs: number = Date.now()
): RawSubscriptionRecord[] {
  if (!html.trim()) return [];
  const $ = cheerio.load(html);
  const results: RawSubscriptionRecord[] = [];

  $("table").each((_, tableEl) => {
    const $table = $(tableEl);
    const structure = extractTableStructure($, $table);
    if (!structure) return;

    const { headers, bodyRows } = structure;
    const cols = mapSubColumns(headers);
    if (cols.name === -1) return;
    if (cols.total === -1 && cols.qib === -1 && cols.retail === -1 && cols.niiFallback === -1) {
      return;
    }

    for (const rowEl of bodyRows) {
      const cells = $(rowEl).find("td").toArray();
      if (cells.length < 2 || cols.name >= cells.length) continue;

      const rawNameCell = $(cells[cols.name]).text().replace(/\s+/g, " ").trim();
      const companyName = cleanCompanyName(rawNameCell);
      if (isPlaceholderCompanyName(companyName)) continue;

      const categoryText =
        cols.category !== -1 && cols.category < cells.length
          ? $(cells[cols.category]).text().trim()
          : "";
      const boardType = detectBoardType(rawNameCell, categoryText, defaultBoardType);

      const readSub = (colIdx: number): number | undefined =>
        colIdx !== -1 && colIdx < cells.length
          ? parseSubscriptionX($(cells[colIdx]).text().trim())
          : undefined;

      const qibSubX = readSub(cols.qib);
      const bNiiSubX = readSub(cols.bNii) ?? readSub(cols.niiFallback);
      const sNiiSubX = readSub(cols.sNii);
      const retailSubX = readSub(cols.retail);
      const employeeSubX = readSub(cols.employee);
      const totalSubX = readSub(cols.total);

      if (
        qibSubX === undefined &&
        bNiiSubX === undefined &&
        sNiiSubX === undefined &&
        retailSubX === undefined &&
        employeeSubX === undefined &&
        totalSubX === undefined
      ) {
        continue;
      }

      results.push({
        companyName,
        boardType,
        source: sourceName,
        isAuthoritative: false,
        qibSubX,
        bNiiSubX,
        sNiiSubX,
        retailSubX,
        employeeSubX,
        totalSubX,
        subUpdatedAtMs: nowMs
      });
    }
  });

  return results;
}

/**
 * Extracts table text trimmed to maxChars (default 15,000) for optional Gemini HTML fallback.
 * Returns empty string if the HTML contains zero <table> elements so Gemini is never called
 * on JS-rendered shell pages (e.g. Next.js pages with no static tables).
 */
export function extractTrimmedTablesText(html: string, maxChars: number = 15_000): string {
  if (!html.trim()) return "";
  const $ = cheerio.load(html);
  if ($("table").length === 0) return "";
  $("script, style, noscript, svg, iframe, nav, footer").remove();

  const lines: string[] = [];
  $("table").each((idx, tableEl) => {
    const tableLines: string[] = [];
    $(tableEl)
      .find("tr")
      .each((_, tr) => {
        const cells = $(tr)
          .find("th, td")
          .toArray()
          .map((c) => $(c).text().replace(/\s+/g, " ").trim())
          .filter((t) => t.length > 0);
        if (cells.length > 0) {
          tableLines.push(cells.join(" | "));
        }
      });
    if (tableLines.length >= 2) {
      lines.push(`--- TABLE ${idx + 1} ---`, ...tableLines);
    }
  });

  const text = lines.join("\n").trim();
  if (!text) return "";

  if (text.length > maxChars) {
    return text.slice(0, maxChars);
  }
  return text;
}
