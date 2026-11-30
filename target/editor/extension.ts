// Editor extension (pxtarget.json appTheme.extendEditor), loaded by pxt as editor.js.
// blocklyPatch runs on every Blocks file before it loads, so projects saved by an older editor can be upgraded.

namespace halisoncode.editor {
    // Commit d506004 (issue #125) turned the Block dropdown of these blocks into an item input (halisoncode_item shadow).
    // A project saved before that has <field name="item">Block.Sandstone</field> where the block now has an input, and
    // the value was lost on load (the slot came back as 0, which setItem reads as air). Turn the field into the
    // halisoncode_block reporter the editor makes for a Block argument today, so the value survives.
    const ITEM_SLOTS: { [blockType: string]: string } = {
        agent_set_item: "blockOrItem",
        agent_take_item: "item",
        agent_container_count: "item",
    };

    export function upgradeItemFields(root: Element): void {
        const doc = root.ownerDocument;
        for (const block of Array.from(root.getElementsByTagName("block"))) {
            const slot = ITEM_SLOTS[block.getAttribute("type")];
            const field = slot && Array.from(block.children).find(c => c.tagName === "field" && c.getAttribute("name") === slot);
            if (!field) continue;
            const value = doc.createElementNS(block.namespaceURI, "value");
            value.setAttribute("name", slot);
            const shadow = doc.createElementNS(block.namespaceURI, "shadow");
            shadow.setAttribute("type", "halisoncode_item");
            shadow.appendChild(fieldOf(doc, block.namespaceURI, "item", "Item.Coal"));
            const reporter = doc.createElementNS(block.namespaceURI, "block");
            reporter.setAttribute("type", "halisoncode_block");
            reporter.appendChild(fieldOf(doc, block.namespaceURI, "block", field.textContent));
            value.appendChild(shadow);
            value.appendChild(reporter);
            block.replaceChild(value, field);
        }
    }

    function fieldOf(doc: Document, ns: string, name: string, text: string): Element {
        const field = doc.createElementNS(ns, "field");
        field.setAttribute("name", name);
        field.textContent = text;
        return field;
    }

    // Issue #483: a MakeCode for Minecraft project, from a share link or an exported .mkcd file, opens as a new project.
    // Its blocks are left out (their types are MakeCode's), so it opens in JavaScript (Python stays Python), and each
    // line with a call this editor does not know gets a comment above it. Once every call is known, Blocks converts the
    // JavaScript. Full compatibility is #370.

    /** The script id of a MakeCode share link (https://minecraft.makecode.com/_abc..., makecode.com/S1234-...), or undefined. */
    export function shareId(url: string): string | undefined {
        const m = /^\s*(?:(?:https?:\/\/)?(?:[a-z0-9-]+\.)*makecode\.com\/(?:v\d+\/)?)?(_[a-z0-9]{12}|S?\d{5}(?:-\d{5}){3})(?:[\/?#&].*)?\s*$/i.exec(url || "");
        return m ? m[1] : undefined;
    }

    export interface Unknown {
        name: string;
        lines: number[];
    }

    // MakeCode for Minecraft namespaces this editor may lack, so their calls are checked too.
    const MAKECODE_NAMESPACES = ["agent", "ai", "blocks", "builder", "gameplay", "loops", "mobs", "player", "positions", "shapes"];

    /** Comments and string contents blanked out, line breaks kept, so line numbers stay. */
    function codeOnly(source: string, python: boolean): string {
        const blank = (s: string) => s.replace(/[^\n]/g, " ");
        let code = python ? source : source.replace(/\/\*[\s\S]*?\*\//g, blank);
        code = code.replace(/`(?:[^`\\]|\\[\s\S])*`/g, blank);
        code = code.replace(/"(?:[^"\\\n]|\\.)*"|'(?:[^'\\\n]|\\.)*'/g, s => s[0] + blank(s.slice(1, -1)) + s[0]);
        return code.replace(python ? /#.*$/gm : /\/\/.*$/gm, blank);
    }

    /** Every match of a global regex (matchAll is newer than this file's es2017). */
    function allMatches(text: string, regex: RegExp): RegExpExecArray[] {
        const out: RegExpExecArray[] = [];
        for (let m = regex.exec(text); m; m = regex.exec(text)) out.push(m);
        return out;
    }

    /**
     * The calls in source this editor does not know, with 1-based lines: a.b where a is one of namespaces and a.b is
     * not known, and bare UPPER_CASE names (MakeCode for Minecraft's FORWARD, GRASS) neither known nor declared.
     */
    export function unknownNames(source: string, python: boolean, known: (name: string) => boolean, namespaces: string[]): Unknown[] {
        const code = codeOnly(source, python);
        const declared = new Set<string>();
        for (const m of allMatches(code, /\b(?:let|const|var|function|class|enum|namespace|def)\s+([A-Za-z_]\w*)/g)) declared.add(m[1]);
        if (python) for (const m of allMatches(code, /^\s*([A-Za-z_]\w*)\s*=[^=]/gm)) declared.add(m[1]);
        const found = new Map<string, number[]>();
        code.split("\n").forEach((text, i) => {
            for (const m of allMatches(text, /(^|[^.\w])([A-Za-z_]\w*)(?:\.([A-Za-z_]\w*))?/g)) {
                const first = m[2], member = m[3];
                let name: string;
                if (member) name = namespaces.indexOf(first) >= 0 && !known(first + "." + member) ? first + "." + member : undefined;
                else name = /^[A-Z][A-Z0-9_]+$/.test(first) && !declared.has(first) && !known(first) ? first : undefined;
                if (!name) continue;
                const lines = found.get(name) || [];
                if (lines[lines.length - 1] !== i + 1) lines.push(i + 1);
                found.set(name, lines);
            }
        });
        return Array.from(found, ([name, lines]) => ({ name, lines }));
    }

    /** source with a comment line, indented as the line, above each line that has unknown names. */
    export function markUnknown(source: string, python: boolean, unknown: Unknown[], say: (names: string) => string): string {
        const byLine = new Map<number, string[]>();
        for (const u of unknown) for (const line of u.lines) byLine.set(line, (byLine.get(line) || []).concat(u.name));
        return source.split("\n").map((text, i) => {
            const names = byLine.get(i + 1);
            return names ? `${/^\s*/.exec(text)[0]}${python ? "#" : "//"} ${say(names.join(", "))}\n${text}` : text;
        }).join("\n");
    }

    /**
     * A MakeCode for Minecraft project's files made into one for this editor: only the core package, no target
     * versions, main.blocks empty so the blocks are made from main.ts, and the unknown calls of main.py (a Python
     * project) or main.ts marked.
     */
    export function convertProject(files: { [name: string]: string }, editor: string, known: (python: boolean) => (name: string) => boolean,
        namespaces: string[], say: (names: string) => string): { files: { [name: string]: string }, unknown: Unknown[] } {
        const out: { [name: string]: string } = {};
        for (const name of Object.keys(files)) out[name] = files[name];
        const config = JSON.parse(files["pxt.json"] || "{}");
        config.dependencies = { core: "*" };
        delete config.targetVersions;
        delete config.testDependencies;
        const python = editor === "pyprj" && typeof files["main.py"] === "string";
        const main = python ? "main.py" : "main.ts";
        const unknown = unknownNames(files[main] || "", python, known(python), namespaces);
        out[main] = markUnknown(files[main] || "", python, unknown, say);
        if (!python) out["main.blocks"] = "";
        const list: string[] = Array.isArray(config.files) ? config.files.slice() : [];
        for (const name of ["main.blocks", main]) if (list.indexOf(name) < 0) list.push(name);
        config.files = list.filter(name => typeof out[name] === "string");
        out["pxt.json"] = JSON.stringify(config, null, 4);
        return { files: out, unknown };
    }

    declare function lf(format: string, ...args: any[]): string;

    let projectView: any;

    /** The editor's own API names (TypeScript and Python) and namespaces, from the target's API info. */
    function apiNames(): { known: (python: boolean) => (name: string) => boolean, namespaces: string[] } {
        const ts = new Set<string>(), py = new Set<string>(), namespaces = new Set<string>(MAKECODE_NAMESPACES);
        const info = (window as any).pxt.appTarget.apiInfo || {};
        for (const pkg of Object.keys(info)) {
            const byQName = (info[pkg].apis && info[pkg].apis.byQName) || {};
            for (const qName of Object.keys(byQName)) {
                ts.add(qName);
                py.add(byQName[qName].pyQName || qName);
                if (/^[a-z]\w*\./.test(qName)) namespaces.add(qName.split(".")[0]);
            }
        }
        return { known: python => name => (python ? py : ts).has(name), namespaces: Array.from(namespaces) };
    }

    /** A plain dialog over the editor: a heading, paragraphs and code items, and Ok. */
    function showDialog(title: string, paragraphs: string[], items: [string, string][] = [], after: string[] = []): void {
        const box = document.createElement("div");
        box.className = "halisoncode-import-report";
        box.setAttribute("role", "dialog");
        box.setAttribute("aria-modal", "true");
        box.style.cssText = "position:fixed;inset:0;z-index:2000;display:flex;align-items:center;justify-content:center;background:rgba(0,0,0,.5)";
        const card = document.createElement("div");
        card.style.cssText = "background:#fff;color:#222;max-width:34em;max-height:80vh;overflow:auto;padding:1.5em;border-radius:6px";
        const add = (tag: string, text: string, parent: Element = card) => {
            const element = document.createElement(tag);
            element.textContent = text;
            parent.appendChild(element);
            return element;
        };
        add("h2", title);
        paragraphs.forEach(p => add("p", p));
        if (items.length) {
            const list = add("ul", "");
            for (const [code, rest] of items) {
                const item = add("li", "", list);
                add("code", code, item);
                item.appendChild(document.createTextNode(" " + rest));
            }
        }
        after.forEach(p => add("p", p));
        const ok = add("button", lf("Ok")) as HTMLButtonElement;
        ok.className = "ui button primary";
        ok.onclick = () => box.remove();
        box.appendChild(card);
        document.body.appendChild(box);
        ok.focus();
    }

    const minecraftImporter = {
        id: "halisoncode-makecode-minecraft",
        canImport: (data: any) => !!(data && data.meta && /(^|\/)minecraft$/.test(data.meta.cloudId || "")),
        importAsync: async (view: any, data: any) => {
            const files = typeof data.source === "string" ? JSON.parse(data.source) : data.source;
            const config = JSON.parse(files["pxt.json"] || "{}");
            const name = data.meta.name || config.name || lf("Untitled");
            const editor = data.meta.editor || config.preferredEditor || "blocksprj";
            const apis = apiNames();
            const converted = convertProject(files, editor, apis.known, apis.namespaces, names => lf("Halison Code does not know {0}", names));
            const pxt = (window as any).pxt;
            view.importHex({ meta: { cloudId: pxt.CLOUD_ID + pxt.appTarget.id, editor, name }, source: JSON.stringify(converted.files) });
            const title = lf("Imported from MakeCode for Minecraft");
            if (!converted.unknown.length) showDialog(title, [lf("{0} uses only calls that Halison Code knows. It opens in JavaScript: press Blocks to see it as blocks.", name)]);
            else showDialog(title,
                [lf("Halison Code does not know these calls in {0} yet. They are underlined in red, and each line that has them got a comment above it:", name)],
                converted.unknown.map(u => [u.name, lf("line {0}", u.lines.join(", "))] as [string, string]),
                [lf("Change them to Halison Code calls. Then Blocks shows the program as blocks, and it can run. The line numbers are from before the comments were added.")]);
        },
    };

    /** Fetches a MakeCode for Minecraft share link's project from makecode.com and imports it: the only network use. */
    export async function importShared(id: string): Promise<void> {
        try {
            const base = "https://makecode.com/api/" + encodeURIComponent(id);
            const get = async (url: string) => {
                const response = await fetch(url, { credentials: "omit" });
                if (!response.ok) throw new Error(lf("makecode.com answered {0} for {1}.", response.status, id));
                return response.json();
            };
            const [meta, files] = await Promise.all([get(base), get(base + "/text")]);
            if (meta.target !== "minecraft") throw new Error(lf("{0} is a project for MakeCode {1}, not MakeCode for Minecraft.", id, meta.target));
            await minecraftImporter.importAsync(projectView, { meta: { cloudId: "pxt/minecraft", editor: meta.editor, name: meta.name }, source: files });
        } catch (e) {
            showDialog(lf("Could not import the project"), [e && e.message || String(e)]);
        }
    }

    const pxtEditor = (window as any).pxt.editor;
    pxtEditor.halisoncodeShareId = shareId;
    pxtEditor.halisoncodeImportShared = importShared;
    pxtEditor.initExtensionsAsync = (opts: any) => {
        projectView = opts && opts.projectView;
        return Promise.resolve({
            blocklyPatch: (pkgTargetVersion: string, dom: Element) => upgradeItemFields(dom),
            hexFileImporters: [minecraftImporter],
        });
    };
}
