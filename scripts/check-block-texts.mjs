// Every block label has a Norwegian text (issue #434). Run after the pxt target is built (target/node_modules and
// target/libs/core/_locales exist): node scripts/check-block-texts.mjs
//   1. pxt's own blocks (loops, logic, math, variables, ...): every pxt.Util.blf("...") label in pxt-core's editor has
//      an entry in target/locales/nb/strings.json.
//   2. Our blocks: every "|block" string pxt writes for target/libs/core has an entry in
//      target/locales/nb/halisoncode/core-strings.json.
//   3. Hover texts (issue #383): every description and parameter text pxt writes for our own API in
//      target/libs/core/_locales/core-jsdoc-strings.json has an entry in
//      target/locales/nb/halisoncode/core-jsdoc-strings.json. pxt's own lists, text and maths are left out.
//   4. Examples (issue #383): the hover text of every block of ours has a use case, "For example: ..." in English and
//      "For eksempel: ..." in Norwegian. Pickers whose block is only their field (such as "%item") are left out.
// Prints the missing labels and exits 1 when there is one.
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const read = path => readFileSync(join(root, path), "utf8");

const missing = [];

const pxtapp = read("target/node_modules/pxt-core/built/web/pxtapp.js");
const pxtStrings = JSON.parse(read("target/locales/nb/strings.json"));
const call = /pxt\.Util\.blf\("((?:[^"\\]|\\.)*)"\)/g;
const pxtLabels = new Set([...pxtapp.matchAll(call)].map(m => JSON.parse(`"${m[1]}"`)));
for (const label of pxtLabels) if (!(label in pxtStrings)) missing.push(`target/locales/nb/strings.json: ${JSON.stringify(label)}`);

const ours = JSON.parse(read("target/libs/core/_locales/core-strings.json"));
const ourStrings = JSON.parse(read("target/locales/nb/halisoncode/core-strings.json"));
// Left out: item names and modern block names (ItemEnumTest and BlockEnumTest check the ones that need a text), namespace names (the category name comes
// from {id:category}), statement aliases (blockAliasFor: pxt shows the aliased call's text) and labels that are only
// arguments, such as "%item".
// Modern blocks (issue #29) are left out like items: their value is an item code (1 << 20 and up), and they use their
// item's Norwegian label where there is one (BlockEnumTest checks that), else English.
const modernBlocks = new Set([...read("target/libs/core/blocks.d.ts").matchAll(/^\s+(\w+) = (\d+)/gm)]
    .filter(m => Number(m[2]) >= 1 << 20).map(m => `Block.${m[1]}|block`));
const needsText = key => key.endsWith("|block") && !key.startsWith("Item.") && !modernBlocks.has(key) && !/\._\w+Statement\|block$/.test(key)
    && !key.startsWith("_py|") && (key.includes(".") || /[%$]/.test(ours[key])) && /[A-Za-z]/.test(ours[key].replace(/[%$][\w=]+/g, ""));
const blockKeys = Object.keys(ours).filter(needsText);
for (const key of blockKeys) if (!(key in ourStrings)) missing.push(`target/locales/nb/halisoncode/core-strings.json: ${JSON.stringify(key)}`);

const jsdoc = JSON.parse(read("target/libs/core/_locales/core-jsdoc-strings.json"));
const jsdocStrings = JSON.parse(read("target/locales/nb/halisoncode/core-jsdoc-strings.json"));
// Namespaces and classes that pxt-core brings (Array, Math, String and so on) are not ours.
const PXT_OWN = new Set(["Array", "Array@type", "Boolean", "Infinity", "Math", "NaN", "Number", "Object", "String", "String@type",
    "StringMap", "_py", "colorHelpers", "parseFloat", "parseInt", "randint"]);
const hoverKeys = Object.keys(jsdoc).filter(key => !PXT_OWN.has(key.split("|")[0].split(".")[0]) && jsdoc[key].trim());
for (const key of hoverKeys) if (!jsdocStrings[key]?.trim()) missing.push(`target/locales/nb/halisoncode/core-jsdoc-strings.json: ${JSON.stringify(key)}`);

const namespaces = new Set(Object.keys(jsdoc).map(key => key.split("|")[0]).filter(key => Object.keys(jsdoc).some(k => k.startsWith(key + "."))));
const exampleKeys = Object.keys(ours).filter(key => key.endsWith("|block")).map(key => key.slice(0, -"|block".length))
    .filter(key => key in jsdoc && !namespaces.has(key) && !PXT_OWN.has(key.split(".")[0]) && !/^%\w+$/.test(ours[key + "|block"]));
for (const key of exampleKeys) {
    if (!jsdoc[key].includes("For example: ")) missing.push(`target/sim/api.ts or target/libs/core/ns.ts: ${key} has no "For example: " in its doc comment`);
    else if (!jsdocStrings[key]?.includes("For eksempel: ")) missing.push(`target/locales/nb/halisoncode/core-jsdoc-strings.json: ${key} has no "For eksempel: "`);
}

if (missing.length) {
    console.error(`check-block-texts: ${missing.length} block labels, hover texts or examples are missing:\n  ${missing.join("\n  ")}`);
    process.exit(1);
}
console.log(`check-block-texts: ok (${pxtLabels.size} pxt labels, ${blockKeys.length} of our block labels, ${hoverKeys.length} of our hover texts, ${exampleKeys.length} examples)`);
