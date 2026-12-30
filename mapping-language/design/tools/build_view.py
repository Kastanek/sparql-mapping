#!/usr/bin/env python3
"""Builds the local view of the mapping-language design.

Reads
- design/decisions/*.md  one decision (D) or open question (Q) per file, with a
                          small front matter (origin: where the answer comes from);
- MappingLanguage.g4     the grammar (src/main/antlr4/…), the single source of its rules;
- design/grammar.md      the prose explaining the grammar, section by section;
- design/examples/*.map  example documents (examples/invalid/ must be rejected);
- design/origins.md      where every construct comes from, one entry per construct;
- the other documents    inputs.md, engine-analysis.md, coverage.md, README.md, which open
                          in the side panel from the links that point at them;

then regenerates design/decisions.md (the index) and writes
target/design-view/index.html, a self-contained page (not committed).

Needs pandoc (Markdown -> HTML) and Maven: ANTLR generates the playground's
JavaScript parser from the same grammar as the Java one (profile design-view).

    python3 mapping-language/design/tools/build_view.py [--open]
"""

import json
import re
import shutil
import subprocess
import sys
import webbrowser
from datetime import datetime
from pathlib import Path

DESIGN = Path(__file__).resolve().parent.parent
ITEMS_DIR = DESIGN / "decisions"
EXAMPLES_DIR = DESIGN / "examples"
GRAMMAR = DESIGN / "grammar.md"
ORIGINS_FILE = DESIGN / "origins.md"
INDEX = DESIGN / "decisions.md"
TEMPLATE = Path(__file__).with_name("view.html")
PLAYGROUND = Path(__file__).with_name("playground.js")
RUNTIME = Path(__file__).with_name("vendor") / "antlr4-4.13.2.web.cjs"
MODULE = DESIGN.parent
G4 = MODULE / "src/main/antlr4/cz/iocb/sparql/mapping/language/grammar/MappingLanguage.g4"
GENERATED_JS = MODULE / "target/generated-sources/antlr4-js/cz/iocb/sparql/mapping/language/grammar"
OUT = DESIGN.parent / "target" / "design-view" / "index.html"

TOPICS = [
    ("structure", "Document"),
    ("sources", "Sources"),
    ("grammar", "Syntax"),
    ("terms", "Mapped terms"),
    ("iri", "IRI classes"),
    ("literals", "Literals"),
    ("bnodes", "Blank nodes"),
    ("extensions", "Extensions"),
    ("coverage", "Engine coverage"),
    ("scope", "Scope"),
]
STATUSES = ("decided", "leaning", "open")
# when a question is to be answered; the questions are shown in this order, the decided items after them
GROUPS = [
    ("now", "Decide now", "the shape of the language rests on these"),
    ("second", "Second round", "each can wait until the first group is settled"),
    ("details", "Details of the notation", "names, keywords, quoting"),
]
GOOGLE_DOC = "https://docs.google.com/document/d/1GdcgyFMBqfCM3AXO1TJe4A0VmlqPMjezjXMksgaYLTo/edit?tab=t.0"
ORIGINS = [                                       # id, label, link, tooltip
    ("google-doc", "Google Doc", GOOGLE_DOC, "Mapping Language, from the supervisor's last e-mail"),
    ("email", "Supervisor's e-mail", "", "2026-10-13, the state of the engine"),
    ("meeting", "Meeting", "", ""),
    ("me", "Me", "", ""),
    ("proposal", "Proposal", "", ""),
]
DOCUMENTS = [
    ("inputs.md", "Inputs"),
    ("engine-analysis.md", "Engine analysis"),
    ("coverage.md", "Coverage"),
    ("README.md", "About"),
]
SOURCES = [                                       # of origins.md: name, link
    ("TriG", "https://www.w3.org/TR/rdf12-trig/"),
    ("Ontop", "https://ontop-vkg.org/guide/advanced/mapping-language.html"),
    ("Virtuoso", "https://docs.openlinksw.com/virtuoso/rdfviewquadmapatternsvalueandiriclasses/"),
    ("SQL", ""),
    ("R2RML", "https://www.w3.org/TR/r2rml/"),
    ("RDF", ""),
    ("OWL 2", ""),
    ("Google Doc", GOOGLE_DOC),
    ("engine", ""),
    ("own", ""),
]
VERDICTS = ("kept", "changed", "replaced", "dropped", "new")
RULE_STATUSES = ("new", "changed", "trig")
ORIGIN_LABEL = {o[0]: o[1] for o in ORIGINS}

warnings = []


def fail(message):
    sys.exit(f"build_view: {message}")


def unquote(value):
    if len(value) >= 2 and value[0] == value[-1] == '"':
        return re.sub(r'\\(["\\])', r'\1', value[1:-1])
    return value


# ---------------------------------------------------------------- decisions

def parse_item(path):
    text = path.read_text(encoding="utf-8")
    match = re.match(r"---\n(.*?)\n---\n", text, re.S)
    if not match:
        fail(f"{path.name}: missing front matter")
    meta = {}
    for line in match.group(1).splitlines():
        key, sep, value = line.partition(":")
        if not sep:
            fail(f"{path.name}: bad front matter line {line!r}")
        meta[key.strip()] = unquote(value.strip())
    for key in ("id", "title", "status", "topic", "summary", "origin"):
        if not meta.get(key):
            fail(f"{path.name}: front matter lacks {key!r}")
    if meta["status"] not in STATUSES:
        fail(f"{path.name}: status must be one of {', '.join(STATUSES)}")
    if meta["topic"] not in dict(TOPICS):
        fail(f"{path.name}: unknown topic {meta['topic']!r}")
    origin = [o.strip() for o in meta["origin"].split(",") if o.strip()]
    unknown = [o for o in origin if o not in ORIGIN_LABEL]
    if unknown:
        fail(f"{path.name}: unknown origin {', '.join(unknown)}")
    if not re.fullmatch(r"[DQ]\d+", meta["id"]):
        fail(f"{path.name}: id must be D<n> or Q<n>")
    if (meta["id"][0] == "D") != (meta["status"] == "decided"):
        fail(f"{path.name}: D items are decided, Q items are not")
    if meta["id"][0] == "Q" and not meta.get("question"):
        fail(f"{path.name}: a question needs 'question'")
    known = [g for g, _, _ in GROUPS]
    if meta["id"][0] == "Q" and meta.get("group") not in known:
        fail(f"{path.name}: a question needs 'group', one of {', '.join(known)}")
    if meta["id"][0] == "D" and "group" in meta:
        fail(f"{path.name}: a decided item has no 'group'")
    if not re.fullmatch(r"\d*", meta.get("order", "")):
        fail(f"{path.name}: order must be a number")
    listed = lambda key: [d.strip() for d in meta.get(key, "").split(",") if d.strip()]
    body = text[match.end():]
    answer = "## Decision" if meta["id"][0] == "D" else "## Proposal"
    for heading in ("## Options", answer, "## Why", "## History"):
        if meta["status"] != "open" and heading not in body:
            warnings.append(f"{path.name}: no '{heading}' section")
    return {
        "id": meta["id"],
        "title": meta["title"],
        "status": meta["status"],
        "group": meta.get("group", "decided"),
        "order": int(meta.get("order") or 0),
        "merged": listed("merged"),
        "splitFrom": listed("split-from"),
        "topic": meta["topic"],
        "summary": "" if meta["summary"] == "—" else meta["summary"],
        "question": meta.get("question", ""),
        "origin": origin,
        "depends": listed("depends"),
        "file": path.name,
        "uri": path.as_uri(),
        "body": text[match.end():].strip() + "\n",
    }


def sort_key(item):
    groups = [g for g, _, _ in GROUPS] + ["decided"]
    return (groups.index(item["group"]), item["order"] or float("inf"), int(item["id"][1:]))


def check_cycles(items):
    """An item cannot build on one that builds on it."""
    depends = {i["id"]: i["depends"] for i in items}
    done = set()

    def visit(item, path):
        if item in path:
            fail(f"depends has a cycle: {' -> '.join(path[path.index(item):] + [item])}")
        if item not in done:
            for d in depends[item]:
                visit(d, path + [item])
            done.add(item)

    for item in depends:
        visit(item, [])


def render(markdown):
    result = subprocess.run(["pandoc", "-f", "gfm", "-t", "html", "--wrap=none"],
                            input=markdown, capture_output=True, text=True)
    if result.returncode != 0:
        fail(f"pandoc failed: {result.stderr.strip()}")
    return result.stdout


def render_inline(markdown):
    html = render(markdown).strip()
    return re.sub(r"^<p>(.*)</p>$", r"\1", html, flags=re.S)


def index_link(markdown):
    """Links in front matter are relative to decisions/; the index is one level up."""
    markdown = re.sub(r"\]\(([\w-]+\.md)", r"](decisions/\1", markdown)
    return re.sub(r"\]\(\.\./", "](", markdown)


def write_index(items):
    topic = dict(TOPICS)
    origin = lambda i: ", ".join(ORIGIN_LABEL[o] for o in i["origin"])
    link = lambda i: f"[{i['id']}](decisions/{i['file']})"
    cell = lambda s: index_link(s or "—").replace("|", "\\|")
    moved = sorted((old, i) for i in items for old in i["merged"])
    split = [i for i in items if i["splitFrom"]]
    lines = [
        "<!-- Generated by tools/build_view.py from decisions/*.md: edit those files and rerun. -->",
        "",
        "# Decision log",
        "",
        "One file per decision (D*n*) and open question (Q*n*) in [`decisions/`](decisions/).",
        "After editing them run `python3 mapping-language/design/tools/build_view.py`:",
        "it regenerates this index and the local view (`target/design-view/index.html`).",
        "",
        "The questions are in three groups by when they are to be answered.",
    ]
    if moved or split:
        lines += ["", "Numbers are never used again, so some are missing or out of order:", ""]
        lines += [f"- {old} is now in {link(i)}, {i['title']}." for old, i in moved]
        lines += [f"- {link(i)}, {i['title']}, was a part of {', '.join(i['splitFrom'])}." for i in split]
    for name, heading, hint in GROUPS:
        group = [i for i in items if i["group"] == name]
        lines += ["", f"## {heading} ({len(group)})", "", f"{hint[0].upper()}{hint[1:]}.", "",
                  "| # | Question | Topic | Proposal | Origin |", "| --- | --- | --- | --- | --- |"]
        for i in group:
            answer = "*open, no proposal yet*" if i["status"] == "open" else cell(i["summary"])
            lines.append(f"| {link(i)} | **{i['title']}** — {cell(i['question'])} | {topic[i['topic']]} |"
                         f" {answer} | {origin(i)} |")
    decided = [i for i in items if i["group"] == "decided"]
    lines += ["", f"## Decided ({len(decided)})", "",
              "| # | Decision | Topic | Origin |", "| --- | --- | --- | --- |"]
    lines += [f"| {link(i)} | **{i['title']}** — {cell(i['summary'])} | {topic[i['topic']]} | {origin(i)} |"
              for i in decided]
    text = "\n".join(lines) + "\n"
    if not INDEX.exists() or INDEX.read_text(encoding="utf-8") != text:
        INDEX.write_text(text, encoding="utf-8")
        print(f"updated {INDEX.relative_to(DESIGN.parent.parent)}")


# ---------------------------------------------------------------- grammar

def g4_rules(text):
    """(section, annotation, rule text) of MappingLanguage.g4, in file order.

    A line "// ===== Title =====" opens a section; a comment line right above a rule
    annotates it. Rules end at the first ';' outside literals, character sets and
    {…} blocks (options, actions)."""
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    section, pending, out = None, None, []
    pos, n = 0, len(text)
    while pos < n:
        eol = text.find("\n", pos)
        eol = n if eol < 0 else eol
        line = text[pos:eol].strip()
        if not line:
            pending, pos = None, eol + 1
            continue
        banner = re.match(r"//\s*=+\s*(.+?)\s*=+$", line)
        if banner:
            section, pending, pos = banner.group(1), None, eol + 1
            continue
        if line.startswith("//"):
            pending, pos = line[2:].strip(), eol + 1
            continue
        if re.match(r"grammar\b", line):
            pos = eol + 1
            continue
        i = pos                                   # scan the rule up to its ';'
        while i < n and text[i] != ";":
            if text[i] in "'[{":
                close = {"'": "'", "[": "]", "{": "}"}[text[i]]
                i += 1
                while i < n and text[i] != close:
                    i += 2 if text[i] == "\\" else 1
            i += 1
        out.append((section, pending, " ".join(text[pos:i].split())))
        pending, pos = None, i + 1
    return out


def annotation(note, name, ids):
    parts = [p.strip() for p in (note or "").split("·")]
    status = parts[0] if parts and parts[0] else None
    if status not in RULE_STATUSES:
        fail(f"MappingLanguage.g4: rule {name} needs a '// new|changed|trig · …' comment above it")
    refs, notes = [], []
    for p in parts[1:]:
        if re.fullmatch(r"[DQ]\d+(\s+[DQ]\d+)*", p):
            refs += p.split()
        else:
            notes.append(p)
    for ref in refs:
        if ref not in ids:
            fail(f"MappingLanguage.g4: rule {name} refers to unknown {ref}")
    return status, refs, "; ".join(notes)


def parse_grammar(ids):
    rules, keywords, order = [], {}, []
    for section, note, text in g4_rules(G4.read_text(encoding="utf-8")):
        m = re.match(r"(fragment\s+)?(\w+)\s*(options\s*\{([^}]*)\})?\s*:(.*)$", text)
        if not m:
            fail(f"MappingLanguage.g4: cannot read {text[:60]!r}")
        fragment, name, options, body = m.group(1), m.group(2), m.group(4) or "", m.group(5).strip()
        if section and section not in order:
            order.append(section)
        if name[0].isupper():
            literal = re.fullmatch(r"'([A-Za-z]+)'", body)
            if "caseInsensitive" in options and literal:
                keywords[name] = literal.group(1).upper()
                continue
            if fragment or "-> skip" in body:
                continue
            status, refs, extra = annotation(note, name, ids)
            rules.append({"name": name, "expr": body, "status": status, "refs": refs, "note": extra,
                          "kind": "token", "section": section})
        else:
            status, refs, extra = annotation(note, name, ids)
            rules.append({"name": name, "expr": body, "status": status, "refs": refs, "note": extra,
                          "kind": "rule", "section": section})
    for r in rules:                               # diagrams: keywords as keywords, no EOF
        if r["kind"] == "rule":
            expr = re.sub(r"\bEOF\b", "", r["expr"])
            r["expr"] = " ".join(re.sub(r"\b[A-Z]+\b", lambda k: f"'{keywords[k.group(0)]}'"
                                        if k.group(0) in keywords else k.group(0), expr).split())

    text = GRAMMAR.read_text(encoding="utf-8")
    title = re.search(r"^# (.+)$", text, re.M).group(1)
    chunks = re.split(r"^## (.+)$", text, flags=re.M)
    intro = re.sub(r"^# .+\n", "", chunks[0]).strip()
    prose = {h.strip(): b for h, b in zip(chunks[1::2], chunks[2::2])}
    for missing in [s for s in order if s not in prose]:
        warnings.append(f"grammar.md has no '## {missing}' section for the grammar's banner")
    slug = lambda s: re.sub(r"[^a-z0-9]+", "-", s.lower()).strip("-")
    sections = []
    for title_ in order + [h for h in prose if h not in order]:
        parts = []
        if prose.get(title_, "").strip():
            parts.append({"type": "md", "html": render(prose[title_])})
        rs = [r for r in rules if r["section"] == title_]
        if rs:
            parts.append({"type": "rules", "rules": rs})
        ks = [keywords[k] for k in keywords] if title_ == "Keywords" else []
        if ks:
            parts.append({"type": "keywords", "keywords": ks})
        sections.append({"id": slug(title_), "title": title_, "parts": parts})
    return {"title": title, "intro": render(intro), "sections": sections, "keywords": keywords}


# ---------------------------------------------------------------- origins

def slug(heading):
    """The anchor GitHub gives a heading."""
    return re.sub(r"[^\w\- ]", "", heading.lower()).replace(" ", "-")


def parse_origins(items, grammar):
    """The entries of origins.md; its first comment describes their form."""
    text = re.sub(r"<!--.*?-->\n*", "", ORIGINS_FILE.read_text(encoding="utf-8"), flags=re.S)
    files = {i["id"]: i["file"] for i in items}
    names = {r["name"] for s in grammar["sections"] for p in s["parts"] if p["type"] == "rules" for r in p["rules"]}
    title = re.search(r"^# (.+)$", text, re.M).group(1)
    chunks = re.split(r"^## (.+)$", text, flags=re.M)
    sections, described = [], set()

    def local(html):                              # links between the entries
        return re.sub(r'href="#(?=[\w-])', 'href="#origins/', html)

    def entry(heading, body):
        where = f"origins.md: {heading}"
        meta, summary, rest = (body.strip().split("\n\n", 2) + ["", ""])[:3]
        verdict, *parts = [p.strip() for p in " ".join(meta.split()).split(" · ")]
        verdict = verdict.strip("`")
        if verdict not in VERDICTS:
            fail(f"{where}: starts with a line `verdict` · sources · …, the verdict one of {', '.join(VERDICTS)}")
        out = {"id": slug(heading), "title": heading, "verdict": verdict, "sources": [], "similar": [],
               "rules": [], "refs": [], "summaryHtml": local(render_inline(summary))}
        for part in parts:
            if part.startswith("rules "):
                out["rules"] = re.findall(r"`(\w+)`", part)
            elif part.startswith("["):
                for ref, file in re.findall(r"\[([DQ]\d+)\]\(decisions/([^)#]+)\)", part):
                    if files.get(ref) != file:
                        fail(f"{where}: {ref} is not decisions/{file}")
                    out["refs"].append(ref)
            else:
                key, part = ("similar", part[4:]) if part.startswith("cf. ") else ("sources", part)
                out[key] = [s.strip() for s in part.split(",")]
                for s in out[key]:
                    if s not in dict(SOURCES):
                        fail(f"{where}: unknown source {s!r}")
        for r in out["rules"]:
            if r not in names:
                fail(f"{where}: the grammar has no rule {r}")
        described.update(out["rules"])
        code = re.compile(r"^```(\w+)\n(.*?)^```$\n?", re.M | re.S)
        out["code"] = [{"lang": lang, "text": c.rstrip()} for lang, c in code.findall(rest)]
        out["html"] = local(render(code.sub("", rest))) if code.sub("", rest).strip() else ""
        return out

    for name, body in zip(chunks[1::2], chunks[2::2]):
        parts = re.split(r"^### (.+)$", body, flags=re.M)
        sections.append({"id": slug(name), "title": name,
                         "entries": [entry(h.strip(), b) for h, b in zip(parts[1::2], parts[2::2])]})
    ids = [e["id"] for s in sections for e in s["entries"]] + [s["id"] for s in sections]
    for target in re.findall(r"\]\(#([^)]+)\)", text):
        if target not in ids:
            fail(f"origins.md: a link to #{target}, which is no heading")
    for i in {i for i in ids if ids.count(i) > 1}:
        fail(f"origins.md: two headings give the anchor {i}")
    if names - described:
        warnings.append(f"origins.md does not say where these rules come from: {', '.join(sorted(names - described))}")
    return {"title": title, "intro": local(render(re.sub(r"^# .+\n", "", chunks[0]).strip())), "sections": sections}


def generate_parser():
    """The JavaScript lexer and parser of the playground, from the same .g4 as the Java ones."""
    if shutil.which("mvn") is None:
        fail("mvn not found: the playground's parser is generated by ANTLR through Maven")
    cmd = ["mvn", "-q", "-f", str(Path(__file__).with_name("pom.xml")), "generate-sources"]
    result = subprocess.run(cmd[:2] + ["-o"] + cmd[2:], capture_output=True, text=True)
    if result.returncode != 0:
        result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        log = "\n".join(l for l in (result.stdout + result.stderr).splitlines() if not l.startswith("WARNING"))
        fail("ANTLR could not generate the parser:\n" + log)

    def module(path, name):
        code = path.read_text(encoding="utf-8")
        code = re.sub(r"^import .*?;[ \t]*$", "", code, flags=re.M)
        code = re.sub(r"^export default class ", "class ", code, flags=re.M)
        return f"const {name} = (() => {{\n{code}\nreturn {name};\n}})();\n"

    runtime = RUNTIME.read_text(encoding="utf-8")
    return ("const antlr4 = (() => { const exports = {};\n" + runtime + "\nreturn exports.default || exports; })();\n"
            + module(GENERATED_JS / "MappingLanguageLexer.js", "MappingLanguageLexer")
            + module(GENERATED_JS / "MappingLanguageParser.js", "MappingLanguageParser"))


# ---------------------------------------------------------------- main

def main():
    if shutil.which("pandoc") is None:
        fail("pandoc not found (https://pandoc.org/installing.html)")
    items = sorted((parse_item(p) for p in ITEMS_DIR.glob("*.md")), key=sort_key)
    ids = [i["id"] for i in items]
    duplicates = {i for i in ids if ids.count(i) > 1}
    if duplicates:
        fail(f"duplicate ids: {', '.join(sorted(duplicates))}")
    for i in items:
        for d in i["depends"]:
            if d not in ids:
                fail(f"{i['file']}: depends on unknown {d}")
        for old in i["merged"]:
            if old in ids:
                fail(f"{i['file']}: merged {old} still has a file")
    check_cycles(items)
    write_index(items)

    for i in items:
        i["html"] = render(i["body"])
        i["summaryHtml"] = render_inline(i["summary"]) if i["summary"] else ""
        i["questionHtml"] = render_inline(i["question"]) if i["question"] else ""
        i["text"] = " ".join([i["id"], i["title"], i["question"], i["summary"], i["body"]]).lower()
        del i["body"]

    grammar = parse_grammar(set(ids))
    origins = parse_origins(items, grammar)
    parser_js = generate_parser()
    examples = [{"file": p.name, "uri": p.as_uri(), "text": p.read_text(encoding="utf-8")}
                for p in sorted(EXAMPLES_DIR.glob("*.map"), key=lambda p: (p.name != "hr.map", p.name))]
    invalid = []
    for p in sorted((EXAMPLES_DIR / "invalid").glob("*.map")):
        text = p.read_text(encoding="utf-8")
        head = re.match(r"# Rejected: (.+)", text)
        invalid.append({"file": p.name, "title": head.group(1) if head else p.stem, "text": text})
    # every .map file, for the side panel that opens an example from a link
    map_files = [{"file": p.name, "dir": p.parent.name, "uri": p.as_uri(), "text": p.read_text(encoding="utf-8")}
                 for d in (EXAMPLES_DIR, EXAMPLES_DIR / "invalid", EXAMPLES_DIR / "rejected")
                 for p in sorted(d.glob("*.map"))]
    documents = []
    for name, title in DOCUMENTS:
        path = DESIGN / name
        documents.append({"file": name, "title": title, "uri": path.as_uri(),
                           "html": render(path.read_text(encoding="utf-8"))})

    data = {
        "generated": datetime.now().strftime("%Y-%m-%d %H:%M"),
        "topics": [{"id": t, "label": l} for t, l in TOPICS],
        "groups": [{"id": g, "title": t, "hint": h} for g, t, h in GROUPS],
        "origins": [{"id": o, "label": l, "url": u, "tip": t} for o, l, u, t in ORIGINS],
        "sources": [{"id": s, "url": u} for s, u in SOURCES],
        "derivation": origins,
        "derivationUri": ORIGINS_FILE.as_uri(),
        "items": items,
        "grammar": grammar,
        "grammarUri": GRAMMAR.as_uri(),
        "g4Uri": G4.as_uri(),
        "examples": examples,
        "invalid": invalid,
        "mapFiles": map_files,
        "documents": documents,
    }
    payload = json.dumps(data, ensure_ascii=False).replace("</", "<\\/")
    page = TEMPLATE.read_text(encoding="utf-8").replace("/*__DATA__*/null", payload)
    page = page.replace("/*__PLAYGROUND__*/", PLAYGROUND.read_text(encoding="utf-8"))
    page = page.replace("/*__ANTLR__*/", parser_js.replace("</script", "<\\/script"))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(page, encoding="utf-8")
    for w in warnings:
        print("warning:", w)
    print(f"wrote {OUT}")
    if "--open" in sys.argv[1:]:
        webbrowser.open(OUT.as_uri())


if __name__ == "__main__":
    main()
