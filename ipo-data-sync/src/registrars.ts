export interface RegistrarEntry {
  name: string;
  aliases: readonly string[];
  portalUrl: string;
}

export const REGISTRARS: readonly RegistrarEntry[] = [
  {
    name: "Link Intime (MUFG)",
    aliases: ["link intime", "linkintime", "mufg", "in.mpms.mufg"],
    portalUrl: "https://in.mpms.mufg.com/Initial_Offer/public-issues.html"
  },
  {
    name: "KFin Technologies",
    aliases: ["kfin technologies", "kfintech", "kfin", "kosmic.kfintech", "ris.kfintech"],
    portalUrl: "https://kosmic.kfintech.com/ipostatus/"
  },
  {
    name: "Bigshare Services",
    aliases: ["bigshare services", "bigshare", "bigshareonline"],
    portalUrl: "https://ipo.bigshareonline.com/IPO_Status.html"
  },
  {
    name: "Skyline Financial",
    aliases: ["skyline financial", "skylinerta"],
    portalUrl: "https://www.skylinerta.com/ipo.php"
  },
  {
    name: "Maashitla Securities",
    aliases: ["maashitla securities", "maashitla"],
    portalUrl: "https://maashitla.com/allotment-status/public-issues"
  },
  {
    name: "Cameo Corporate",
    aliases: ["cameo corporate", "cameoindia"],
    portalUrl: "https://ipo.cameoindia.com/"
  },
  {
    name: "Purva Sharegistry",
    aliases: ["purva sharegistry", "purvashare"],
    portalUrl: "https://www.purvashare.com/investor-service/ipo-query"
  }
];

const BLOCKED_REGISTRAR_DOMAINS: readonly string[] = [
  "chittorgarh.com",
  "investorgain.com",
  "ipowatch.in"
];

function escapeRegex(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

interface CompiledRegistrar {
  entry: RegistrarEntry;
  portalHost: string;
  aliasRegexes: RegExp[];
}

const COMPILED_REGISTRARS: readonly CompiledRegistrar[] = REGISTRARS.map((entry) => ({
  entry,
  portalHost: new URL(entry.portalUrl).hostname.toLowerCase(),
  aliasRegexes: entry.aliases.map(
    (alias) => new RegExp(`\\b${escapeRegex(alias).replace(/\s+/g, "\\s+")}\\b`, "i")
  )
}));

function isBlockedHost(hostname: string): boolean {
  const lower = hostname.trim().toLowerCase().replace(/\.$/, "");
  if (!lower) return false;
  return BLOCKED_REGISTRAR_DOMAINS.some(
    (domain) => lower === domain || lower.endsWith(`.${domain}`)
  );
}

/**
 * Returns true if the URL (or host string) belongs to an aggregator domain
 * that must NEVER be written as a registrar URL.
 */
export function isBlockedRegistrarUrl(url: string | undefined | null): boolean {
  if (!url) return false;
  const trimmed = url.trim();
  if (!trimmed) return false;

  try {
    const parsed = new URL(trimmed);
    if (isBlockedHost(parsed.hostname)) {
      return true;
    }
  } catch {
    // Handle scheme-less URLs like "www.chittorgarh.com/..."
    if (
      /(?:^|[./:@])(chittorgarh\.com|investorgain\.com|ipowatch\.in)(?:$|[:/?#])/i.test(trimmed)
    ) {
      return true;
    }
  }

  return false;
}

/**
 * Detects an Indian IPO registrar from arbitrary source text using
 * case-insensitive alias matching on word boundaries.
 * Never guesses from a company name and never returns a default.
 */
export function detectRegistrar(text: string): RegistrarEntry | null {
  if (!text) return null;
  const normalized = text.replace(/\s+/g, " ").trim();
  if (!normalized) return null;

  for (const compiled of COMPILED_REGISTRARS) {
    if (compiled.aliasRegexes.some((rx) => rx.test(normalized))) {
      return compiled.entry;
    }
  }
  return null;
}

/**
 * Resolves a registrar entry whose `portalUrl` host exactly equals the given URL's host.
 * Always rejects blocked aggregator domains and non-http(s) URLs.
 */
export function registrarFromUrl(url: string): RegistrarEntry | null {
  if (!url) return null;
  const trimmed = url.trim();
  if (!trimmed) return null;

  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }

  if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
    return null;
  }

  const host = parsed.hostname.toLowerCase();
  if (isBlockedHost(host)) {
    return null;
  }

  for (const compiled of COMPILED_REGISTRARS) {
    if (compiled.portalHost === host) {
      return compiled.entry;
    }
  }

  return null;
}

/**
 * Resolves a canonical registrar entry from explicit registrar name/URL fields
 * provided by a source. Blocked aggregator URLs are ignored completely.
 */
export function resolveRegistrarFromFields(
  registrarName?: string | null,
  registrarUrl?: string | null
): RegistrarEntry | null {
  const cleanUrl = registrarUrl?.trim() ?? "";
  const urlAllowed = cleanUrl.length > 0 && !isBlockedRegistrarUrl(cleanUrl);

  if (urlAllowed) {
    const byHost = registrarFromUrl(cleanUrl);
    if (byHost) return byHost;
  }

  const cleanName = registrarName?.trim() ?? "";
  if (cleanName) {
    const byName = detectRegistrar(cleanName);
    if (byName) return byName;
  }

  if (urlAllowed) {
    const byUrlAlias = detectRegistrar(cleanUrl);
    if (byUrlAlias) return byUrlAlias;
  }

  return null;
}
