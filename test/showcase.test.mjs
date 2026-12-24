// The showcase as it is published: built once, then read back.
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
execFileSync(process.execPath, [join(root, "scripts/showcase.mjs")]);
const read = (path) => readFileSync(join(root, path), "utf8");
const pages = { en: "_site/index.html", fr: "_site/fr/index.html" };
const { version } = JSON.parse(read("package.json"));

test("both pages show the version, the source and the legal notice", () => {
  for (const [lang, path] of Object.entries(pages)) {
    const html = read(path);
    assert.match(html, new RegExp(`<html lang="${lang}">`));
    assert.ok(html.includes(`Version ${version}<`), `${path} shows ${version}`);
    assert.ok(html.includes('href="https://github.com/CostardRouge/metube-tv"'), `${path} links its code`);
    assert.ok(html.includes(lang === "fr" ? "Mentions légales" : "Legal notice"));
    assert.ok(!html.includes("{{"), `${path} has a hole left`);
  }
});

test("every local file a page names is published", () => {
  for (const path of Object.values(pages)) {
    for (const [, href] of read(path).matchAll(/(?:href|src|poster)="([^"#:]+)"/g)) {
      const target = join(root, dirname(path), href);
      assert.ok(existsSync(target), `${path} names ${href}`);
    }
  }
});

test("the touch icon is 180 px and opaque, as iOS wants it", () => {
  const png = readFileSync(join(root, "_site/apple-touch-icon.png"));
  assert.deepEqual([png.readUInt32BE(16), png.readUInt32BE(20)], [180, 180]);
  assert.equal(png[25], 2, "colour type 2: RGB, no alpha");
});

test("llms.txt is published and names both pages", () => {
  const text = read("_site/llms.txt");
  for (const page of ["metube-tv/)", "metube-tv/fr/)"]) assert.ok(text.includes(page));
});

test("the page counts nobody, as its legal notice says", () => {
  assert.doesNotMatch(read("_site/site.js") + read(pages.en), /insight\.|data-website-id|localStorage|document\.cookie|fetch\(/);
});

test("the app takes its version from package.json", () => {
  const gradle = read("app/build.gradle.kts");
  assert.match(gradle, /package\.json/);
  assert.doesNotMatch(gradle, /version(Name|Code) = ["\d]/);
});
