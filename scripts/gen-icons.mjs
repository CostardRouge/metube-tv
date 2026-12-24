// Rasterises showcase/icon.svg into the PNGs a browser's tab and iOS ask for
// (C11). Run by hand when the mark changes; the PNGs are committed.
//   npm i --no-save --no-package-lock sharp && node scripts/gen-icons.mjs
// No manifest nor 192/512 icons: installing the showcase would pass for the app.

import { readFile } from "node:fs/promises";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const { default: sharp } = await import("sharp");
const dir = join(dirname(fileURLToPath(import.meta.url)), "..", "showcase");
const svg = await readFile(join(dir, "icon.svg"), "utf8");
// iOS paints transparency black and rounds the corners itself: full bleed, no alpha.
const square = svg.replace(' rx="24"', "");

const draw = (source, size) => sharp(Buffer.from(source), { density: 300 }).resize(size, size);
await draw(svg, 32).png().toFile(join(dir, "favicon-32.png"));
await draw(square, 180).flatten({ background: "#0f0f10" }).removeAlpha().png().toFile(join(dir, "apple-touch-icon.png"));
