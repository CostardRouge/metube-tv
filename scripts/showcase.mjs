// Puts the showcase together: showcase/ is one page in two languages, published on GitHub Pages.
//   node scripts/showcase.mjs            writes _site/
//   node scripts/showcase.mjs --serve    the same, then serves it on http://localhost:4340/metube-tv/

import { cp, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { createServer } from "node:http";
import { dirname, extname, join, normalize } from "node:path";
import { fileURLToPath } from "node:url";
import { en, fr } from "../showcase/strings.mjs";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const out = join(root, "_site");
const SITE = "https://costardrouge.github.io/metube-tv/";
const STATES = ["play", "controls", "paused", "still", "mini", "window", "home", "rows", "menu"];

const template = await readFile(join(root, "showcase/index.html"), "utf8");
const { version } = JSON.parse(await readFile(join(root, "package.json"), "utf8"));
// "<" is escaped so that no text can close the script it is written in.
const json = (value) => JSON.stringify(value).replaceAll("<", "\\u003c");

const missing = Object.keys(en).filter((key) => !(key in fr)).concat(Object.keys(fr).filter((key) => !(key in en)));
if (missing.length) throw new Error(`Only in one language: ${missing.join(", ")}`);

await rm(out, { recursive: true, force: true });
await mkdir(join(out, "fr"), { recursive: true });
for (const name of ["site.css", "site.js", "icon.svg", "favicon-32.png", "apple-touch-icon.png", "og.png", "llms.txt", "screens", "fonts"]) await cp(join(root, "showcase", name), join(out, name), { recursive: true });

for (const [lang, strings] of [["en", en], ["fr", fr]]) {
  const french = lang === "fr";
  const url = french ? `${SITE}fr/` : SITE;
  const values = {
    ...strings, lang, url, version,
    site: SITE,
    root: french ? "../" : "",
    other: french ? "en" : "fr",
    otherHref: french ? "../" : "fr/",
    locale: french ? "fr_FR" : "en_GB",
    states: json(Object.fromEntries(STATES.map((name) => [name, strings[name]]))),
    jsonld: json({ "@context": "https://schema.org", "@type": "SoftwareApplication", name: "MeTube TV", url, inLanguage: lang, description: strings.description, applicationCategory: "MultimediaApplication", operatingSystem: "Android TV 8.0", softwareVersion: version, image: `${SITE}og.png`, license: "https://opensource.org/licenses/MIT", isAccessibleForFree: true, offers: { "@type": "Offer", price: "0", priceCurrency: "EUR" }, author: { "@type": "Person", name: "Steeve Pommier" } }),
  };
  const fill = (text) => text.replace(/\{\{(\w+)\}\}/g, (_, key) => {
    if (values[key] === undefined) throw new Error(`The page asks for {{${key}}}, which nothing gives`);
    return values[key];
  });
  // Twice: a text may itself ask for the way back to the root.
  await writeFile(join(out, french ? "fr" : "", "index.html"), fill(fill(template)));
}
await writeFile(join(out, "sitemap.xml"), `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n  <url><loc>${SITE}</loc></url>\n  <url><loc>${SITE}fr/</loc></url>\n</urlset>\n`);
console.log("_site/ written");

if (process.argv.includes("--serve")) {
  const types = { ".html": "text/html; charset=utf-8", ".css": "text/css", ".js": "text/javascript", ".svg": "image/svg+xml", ".png": "image/png", ".webp": "image/webp", ".mp4": "video/mp4", ".woff2": "font/woff2", ".txt": "text/plain; charset=utf-8", ".xml": "application/xml" };
  // Under the same path as on Pages, to catch a link that forgets it.
  createServer(async (request, response) => {
    const path = normalize(decodeURIComponent(new URL(request.url ?? "/", "http://localhost").pathname));
    if (!path.startsWith("/metube-tv/")) return response.writeHead(302, { location: "/metube-tv/" }).end();
    const file = join(out, path.slice("/metube-tv/".length), path.endsWith("/") ? "index.html" : "");
    const body = await readFile(file).catch(() => null);
    if (!body) return response.writeHead(404).end("Not found");
    const type = { "content-type": types[extname(file)] ?? "application/octet-stream", "accept-ranges": "bytes" };
    const range = /^bytes=(\d+)-(\d*)$/.exec(request.headers.range ?? "");
    if (!range) return response.writeHead(200, type).end(body);
    const from = Number(range[1]), to = Math.min(range[2] ? Number(range[2]) : body.length - 1, body.length - 1);
    response.writeHead(206, { ...type, "content-range": `bytes ${from}-${to}/${body.length}` }).end(body.subarray(from, to + 1));
  }).listen(4340, "127.0.0.1", () => console.log("http://localhost:4340/metube-tv/"));
}
