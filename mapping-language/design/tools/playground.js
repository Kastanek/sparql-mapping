/* Playground of the design view: checks a mapping document with the ANTLR parser generated from
 * MappingLanguage.g4 for JavaScript, the same grammar the Java parser is generated from.
 * Inlined into view.html by build_view.py, after the ANTLR runtime and the generated
 * MappingLanguageLexer / MappingLanguageParser; uses $, esc, go, ruleByName, byId, DATA, colorize
 * and refChip of the view. */

const PG = (() => {
  const P = MappingLanguageParser;
  const KEYWORDS = DATA.grammar.keywords;                 // token name -> keyword, e.g. SOURCE -> "SOURCE"

  /* grammar names of token types: '(' for literals, 'SOURCE' for keywords, IRIREF for the others */
  function typeName(type) {
    if (type === antlr4.Token.EOF) return "EOF";
    const lit = P.literalNames[type], sym = P.symbolicNames[type];
    return lit || (KEYWORDS[sym] ? `'${KEYWORDS[sym]}'` : sym);
  }
  /* tokens in the shape the hints and checks below use: kind WORD for names and keywords,
     PUNCT for punctuation, the token name otherwise; end is exclusive */
  function simple(tok) {
    const lit = P.literalNames[tok.type], sym = P.symbolicNames[tok.type];
    const kind = lit ? (/^'[A-Za-z]+'$/.test(lit) ? "WORD" : "PUNCT") : (KEYWORDS[sym] || sym === "NAME" ? "WORD" : sym);
    return { kind, text: tok.text, start: tok.start, end: tok.stop + 1, name: typeName(tok.type) };
  }
  function expectedOf(recognizer) {
    try {
      const names = [];
      for (const iv of recognizer.getExpectedTokens().intervals || [])
        for (let v = iv.start; v < iv.stop; v++) names.push(typeName(v));
      return [...new Set(names)];
    } catch (e) { return []; }
  }
  function contextOf(recognizer) {
    const out = [];
    for (let c = recognizer._ctx; c; c = c.parentCtx) {
      const n = recognizer.ruleNames[c.ruleIndex];
      if (n && !out.includes(n)) out.push(n);
    }
    return out.slice(0, 5).reverse();
  }

  /* one ANTLR run: lexer errors, tokens, then the parse from `start` */
  function parse(text, start, base = 0) {
    const errors = [];
    const offset = (line, col) => {
      let o = 0;
      for (let l = 1; l < line; l++) o = text.indexOf("\n", o) + 1;
      return o + col;
    };
    const lexer = new MappingLanguageLexer(new antlr4.InputStream(text));
    lexer.removeErrorListeners();
    lexer.addErrorListener({
      syntaxError(rec, sym, line, col) {
        const at = offset(line, col), ch = text[at] || "";
        errors.push({ kind: "lex", start: base + at, end: base + at + 1, char: ch,
          msg: ch === "$" ? "SQL in <code>$$</code> is not closed." : `Unexpected character <code>${esc(ch)}</code>` });
      },
      reportAmbiguity() {}, reportAttemptingFullContext() {}, reportContextSensitivity() {},
    });
    const stream = new antlr4.CommonTokenStream(lexer);
    stream.fill();
    const parser = new MappingLanguageParser(stream);
    parser.removeErrorListeners();
    parser.addErrorListener({
      syntaxError(rec, sym) {
        const eof = !sym || sym.type === antlr4.Token.EOF;
        errors.push({ kind: "parse", start: base + (eof ? text.length : sym.start), end: base + (eof ? text.length : sym.stop + 1),
          token: eof ? null : simple(sym), expected: expectedOf(rec), context: contextOf(rec) });
      },
      reportAmbiguity() {}, reportAttemptingFullContext() {}, reportContextSensitivity() {},
    });
    parser[start]();
    const next = stream.LT(1);
    if (start !== "document" && next && next.type !== antlr4.Token.EOF && !errors.length)
      errors.push({ kind: "parse", start: base + next.start, end: base + next.stop + 1, token: simple(next),
        expected: ["EOF"], context: [start], trailing: start });
    const tokens = stream.tokens.filter(t => t.type !== antlr4.Token.EOF).map(simple)
      .map(t => ({ ...t, start: t.start + base, end: t.end + base }));
    return { tokens, errors };
  }

  /* ------------------------------------------------------------ hints for the usual mistakes */
  function hint(tok, expected, ch) {
    const has = x => expected.includes(x);
    if (ch === "[" || ch === "]")
      return ["<code>[ … ]</code> and <code>[]</code> are not in the language: no row could produce such a blank node. Use a labelled one, e.g. <code>_:addr(id)</code>.", "D2"];
    if (ch === "@") return ["Use the SPARQL-style <code>PREFIX</code> / <code>BASE</code>; a selector is <code>@en</code>, <code>@Z</code> or <code>@+01:00</code>.", "Q1"];
    if (ch === "$") return ["SQL goes between <code>$$</code> and <code>$$</code>.", "Q19"];
    if (ch) return null;
    if (!tok) return has("'SOURCE'") ? ["A mapping ends with <code>SOURCE</code> and a table or <code>$$ SQL $$</code>.", "D1"] : null;
    if (tok.text === "(" && tok.kind === "PUNCT")
      return ["Collections <code>( … )</code> are not in the language: each element would be a fresh blank node.", "D2"];
    if (tok.text === ">>" && has("'~'")) return ["The reifier is mandatory: <code>&lt;&lt; s p o ~ r &gt;&gt;</code>.", "D2"];
    if (tok.text === "{|") return ["An annotation needs an explicit reifier first: <code>~ r {| … |}</code>.", "D2"];
    if (tok.kind === "WORD" && /^(LEFT|RIGHT|FULL|INNER|OUTER|CROSS|NATURAL)$/i.test(tok.text) && !has("NAME"))
      return ["Only <code>JOIN … ON</code> on equal columns has a syntax. Any other join is written as SQL: <code>SOURCE $$ SELECT … $$</code>.", "Q33"];
    if (has("NAME") && /STRING_LITERAL_SINGLE|INTEGER|DECIMAL|DOUBLE|LONG/.test(tok.kind))
      return has("INTEGER")
        ? ["A text constant is written as in SQL: <code>'text'</code>.", "Q7"]
        : ["A name is expected here. A constant may be an argument of a term, e.g. <code>ex:resource(7, id)</code>.", "Q7"];
    if (tok.kind === "LANG_DIR" && /^@(prefix|base)$/i.test(tok.text))
      return ["Use the SPARQL-style <code>PREFIX</code> / <code>BASE</code>, without the final dot.", "Q1"];
    if (tok.kind === "WORD" && (has("IRIREF") || has("PNAME_LN")) && !["a", "true", "false"].includes(tok.text))
      return [`A column needs a class to become a term, e.g. <code>xsd:string(${esc(tok.text)})</code>.`, "D3"];
    if (tok.kind === "IRI_TEMPLATE" || tok.kind === "PNAME_TEMPLATE")
      return ["Templates belong in <code>IRI CLASS</code> declarations; a mapping refers to the class, e.g. <code>ex:person(id)</code>.", "D3"];
    if (tok.text === "TARGET" || (tok.kind === "WORD" && tok.text.toUpperCase() === "TARGET"))
      return ["Every mapping starts with <code>MAPPING</code>; the id after it is optional.", "D1"];
    return null;
  }

  /* ------------------------------------------------------------ checks beyond the grammar */
  const XSD = "http://www.w3.org/2001/XMLSchema#", RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#",
    RDFS = "http://www.w3.org/2000/01/rdf-schema#";
  const up = t => t && t.kind === "WORD" ? t.text.toUpperCase() : "";
  const isP = (t, s) => t && t.kind === "PUNCT" && t.text === s;
  const colName = s => s.startsWith('"') ? s.slice(1, -1) : s.toLowerCase();

  function prefixesOf(tokens) {
    const pf = new Map();
    tokens.forEach((t, i) => {
      if (up(t) === "PREFIX" && tokens[i + 1]?.kind === "PNAME_NS")
        pf.set(tokens[i + 1].text.slice(0, -1), tokens[i + 2]?.kind === "IRIREF" ? tokens[i + 2].text.slice(1, -1) : "");
    });
    return pf;
  }
  function expand(t, pf) {
    if (t.kind === "IRIREF") return t.text.slice(1, -1);
    const c = t.text.indexOf(":");
    return pf.has(t.text.slice(0, c)) ? pf.get(t.text.slice(0, c)) + t.text.slice(c + 1) : null;
  }
  /* the first part of a PATTERN that looks at the text around it: an anchor or a lookaround */
  function anchorOf(pattern) {
    for (const m of pattern.matchAll(/\\Q[^]*?(?:\\E|$)|\\([^])|\[\^?\]?(?:\\[^]|[^\]\\])*\]|\^|\$|\(\?<?[=!]/g))
      if (m[1] ? "AzZGbB".includes(m[1]) : /^(\^|\$|\(\?)/.test(m[0])) return m[0];
    return null;
  }
  function classesOf(tokens, pf, own, warn) {
    const out = new Map();
    for (let i = 0; i < tokens.length; i++) {
      if (!(up(tokens[i]) === "IRI" && up(tokens[i + 1]) === "CLASS")) continue;
      const nameTok = tokens[i + 2];
      if (!nameTok || !isP(tokens[i + 3], "(")) continue;
      const params = [];
      let k = i + 4, expectName = true;
      for (; k < tokens.length && !isP(tokens[k], ")"); k++) {
        if (isP(tokens[k], ",")) { expectName = true; continue; }
        if (expectName && (tokens[k].kind === "WORD" || tokens[k].kind === "STRING_LITERAL_QUOTE")) { params.push(colName(tokens[k].text)); expectName = false; }
      }
      for (let p = i + 4; own && p < k; p++) {
        if (up(tokens[p]) !== "PATTERN" || !/^STRING_LITERAL/.test(tokens[p + 1]?.kind)) continue;
        const text = tokens[p + 1].text.replace(/^("""|'''|"|')([^]*)\1$/, "$2").replace(/\\([^])/g, "$1");
        const anchor = anchorOf(text);
        if (anchor) warn(tokens[p + 1], `<code>${esc(anchor)}</code> does not belong in a <code>PATTERN</code>, which always stands for the whole value.`, "Q4");
      }
      const body = tokens[k + 1], iri = expand(nameTok, pf);
      if (!iri) continue;
      if (own && out.has(iri)) warn(nameTok, `Class <code>${esc(nameTok.text)}</code> is declared twice.`, "D5");
      out.set(iri, { params, tok: nameTok, own });
      if (own && body && /TEMPLATE/.test(body.kind)) {
        const used = [...body.text.matchAll(/\{\s*("[^"]*"|[A-Za-z_][\w$]*)/g)].map(m => colName(m[1]));
        used.filter(u => !params.includes(u)).forEach(u =>
          warn(body, `Placeholder <code>{${esc(u)}}</code> is not a parameter of <code>${esc(nameTok.text)}</code>.`, "Q4"));
        params.filter(p => !used.includes(p)).forEach(p =>
          warn(nameTok, `Parameter <code>${esc(p)}</code> of <code>${esc(nameTok.text)}</code> is not used in its template.`, "Q4"));
      }
    }
    return out;
  }

  function semantics(tokens) {
    const notes = [], outline = [];
    const warn = (t, msg, ref, level = "w") => notes.push({ start: t.start, end: t.end, msg, ref, level });
    const pf = prefixesOf(tokens);
    const classes = classesOf(tokens, pf, true, warn);
    tokens.forEach((t, i) => {
      if (up(t) !== "IMPORT" || tokens[i + 1]?.kind !== "IRIREF") return;
      const name = tokens[i + 1].text.slice(1, -1).split("/").pop();
      const ex = DATA.examples.find(x => x.file === name);
      if (!ex) { warn(tokens[i + 1], `<code>${esc(name)}</code> is not one of the example files, so its classes are unknown here.`, "Q10", "i"); return; }
      const et = parse(ex.text, "document").tokens;
      for (const [iri, c] of classesOf(et, prefixesOf(et), false, () => {})) if (!classes.has(iri)) classes.set(iri, c);
    });
    const reported = new Set();
    tokens.forEach((t, i) => {
      if (!/^PNAME_/.test(t.kind) || up(tokens[i - 1]) === "PREFIX") return;
      const p = t.text.slice(0, t.text.indexOf(":"));
      if (!pf.has(p) && !reported.has(p)) { reported.add(p); warn(t, `Prefix <code>${esc(p)}:</code> is not declared in this file.`, "Q10"); }
    });
    // classes of one column declared by DATATYPE and LITERAL CLASS (Q22, Q23)
    const literalClasses = new Set();
    tokens.forEach((t, i) => {
      const u = up(t);
      if (u !== "DATATYPE" && !(u === "CLASS" && up(tokens[i - 1]) === "LITERAL")) return;
      const iri = tokens[i + 1] && expand(tokens[i + 1], pf);
      if (iri) literalClasses.add(iri);
    });
    const bnodes = new Map();
    for (let i = 0; i < tokens.length; i++) {
      const t = tokens[i];
      let j = i + 1, sel = null;
      if (tokens[j] && (tokens[j].kind === "LANG_DIR" || tokens[j].kind === "ZONE")) { sel = tokens[j]; j++; }
      const call = isP(tokens[j], "(") && t.kind !== "WORD";
      let n = 0;
      if (call) {                                          // arguments = commas + 1; m.id is one argument
        let any = false;
        for (let k = j + 1; k < tokens.length && !isP(tokens[k], ")"); k++) if (isP(tokens[k], ",")) n++; else any = true;
        if (any) n++;
      }
      if (t.kind === "BLANK_NODE_LABEL") {
        const arity = isP(tokens[i + 1], "(") ? n : 0, prev = bnodes.get(t.text);
        if (prev !== undefined && prev !== arity)
          warn(t, `<code>${esc(t.text)}</code> is used with ${prev} and with ${arity} column${arity === 1 ? "" : "s"}; one label must keep one shape.`, "Q8");
        else bnodes.set(t.text, arity);
        continue;
      }
      // a declaration's own name is no use of a class
      if (!call || !(t.kind === "PNAME_LN" || t.kind === "IRIREF") || ["CLASS", "FUNCTION", "PROCEDURE"].includes(up(tokens[i - 1]))) continue;
      const iri = expand(t, pf);
      if (!iri) continue;
      const name = `<code>${esc(t.text)}${sel ? esc(sel.text) : ""}</code>`;
      if (iri === RDF + "langString") {
        if (sel && sel.kind === "ZONE") warn(sel, "A language tag is expected here, e.g. <code>@en</code>.", "Q6");
        if (sel && /--/.test(sel.text)) warn(sel, `A string with a direction is an <code>rdf:dirLangString${esc(sel.text)}</code>.`, "Q6");
        const want = sel ? 1 : 2;
        if (n !== want) warn(t, `${name} takes ${want === 1 ? "1 column" : "2 columns (value, tag)"}, not ${n}.`, "Q6");
      } else if (iri === RDF + "dirLangString") {
        const dir = sel && /^@(ltr|rtl)$/.test(sel.text), tagged = sel && /^@.+--(ltr|rtl)$/.test(sel.text);
        if (!dir && !tagged)
          warn(sel || t, "The direction has to be named: <code>rdf:dirLangString@ltr(value, tag)</code> or <code>rdf:dirLangString@en--ltr(value)</code>.", "Q6");
        else if (n !== (dir ? 2 : 1)) warn(t, `${name} takes ${dir ? "2 columns (value, tag)" : "1 column"}, not ${n}.`, "Q6");
      } else if (iri === RDF + "PlainLiteral" || iri === RDFS + "Resource") {
        if (sel && !(iri === RDFS + "Resource" && sel.text === "@iri"))
          warn(sel, iri === RDFS + "Resource" ? "<code>rdfs:Resource</code> takes no selector but <code>@iri</code>." : "<code>rdf:PlainLiteral</code> takes no selector.", "Q27");
        if (n !== 1) warn(t, `${name} takes 1 column, not ${n}.`, "Q27");
      } else if (iri.startsWith(XSD)) {
        const local = iri.slice(XSD.length), zoned = local === "date" || local === "dateTime";
        const keyword = sel && (sel.text === "@lexical" || (zoned && sel.text === "@zoned"));
        if (sel && !zoned && !keyword) warn(sel, `<code>xsd:${local}</code> takes no selector but <code>@lexical</code>.`, "Q6");
        else if (sel && sel.kind === "LANG_DIR" && sel.text !== "@Z" && !keyword) warn(sel, `<code>xsd:${local}</code> needs a time zone (<code>@Z</code>, <code>@+01:00</code>), <code>@zoned</code> or <code>@lexical</code>.`, "Q6");
        else if (sel && sel.kind === "ZONE" && !/^@[+-]((0\d|1[0-3]):[0-5]\d|14:00)$/.test(sel.text)) warn(sel, "No such time zone: the hours go up to <code>14:00</code>, the minutes to 59.", "Q6");
        const max = zoned && !sel ? 2 : 1;
        if (local === "dateTime" && !sel && n === 1)
          warn(t, `${name} without a zone has no column in the engine: write <code>@Z</code>, <code>@+01:00</code>, or a second column with the zone.`, "Q6");
        else if (n < 1 || n > max) warn(t, `${name} takes ${max === 2 ? "1 or 2 columns (value, zone)" : "1 column"}, not ${n}.`, "Q6");
      } else if (literalClasses.has(iri)) {
        if (sel) warn(sel, "A declared literal class takes no selector.", "Q22");
        if (n !== 1) warn(t, `${name} takes 1 column, not ${n}.`, "Q22");
      } else if (classes.has(iri)) {
        const c = classes.get(iri);
        if (sel) warn(sel, "An IRI class takes no selector.", "Q6");
        if (c.params.length !== n) warn(t, `${name} takes ${c.params.length} column${c.params.length === 1 ? "" : "s"}, not ${n}.`, "D3");
      } else {
        warn(t, `${name} is neither a declared class nor a built-in literal class.`, "D3");
      }
    }
    let pendingId = null;
    tokens.forEach((t, i) => {
      const u = up(t);
      if (u === "IRI" && up(tokens[i + 1]) === "CLASS" && tokens[i + 2]) outline.push({ kind: "class", label: tokens[i + 2].text, tok: tokens[i + 2] });
      if (u === "IMPORT" && tokens[i + 1]) outline.push({ kind: "import", label: tokens[i + 1].text, tok: tokens[i + 1] });
      if (u === "MAPPING") pendingId = tokens[i + 1] && up(tokens[i + 1]) !== "TARGET" ? tokens[i + 1] : null;
      if (u === "TARGET") { outline.push({ kind: "mapping", label: pendingId ? pendingId.text : "anonymous", tok: pendingId || t }); pendingId = null; }
    });
    return { notes, outline, prefixes: pf.size };
  }

  /* ------------------------------------------------------------ the whole check */
  function check(src, start) {
    const t0 = performance.now();
    const { tokens, errors } = parse(src, start);
    const res = { tokens, errors: [], notes: [], outline: [] };
    for (const e of errors) {
      if (e.kind === "lex") { res.errors.push({ ...e, hint: hint(null, [], e.char) }); continue; }
      const tok = e.token;
      res.errors.push({ ...e,
        msg: e.trailing ? `Unexpected <code>${esc(tok.text)}</code> after the end of <code>${esc(e.trailing)}</code>` :
          tok ? `Unexpected <code>${esc(tok.text.length > 40 ? tok.text.slice(0, 40) + "…" : tok.text)}</code>` +
            (tok.kind !== "PUNCT" && tok.kind !== "WORD" ? ` <span class="pg-kind">${tok.kind}</span>` : "") : "Unexpected end of input",
        hint: hint(tok, e.expected) });
    }
    for (const t of tokens) {                            // placeholders: parsed on their own, as in Java
      if (!/TEMPLATE/.test(t.kind)) continue;
      for (const m of t.text.matchAll(/\{[^{}]*\}/g)) {
        const sub = parse(m[0], "placeholder", t.start + m.index);
        if (!sub.errors.length) continue;
        const bad = sub.errors[0];
        res.errors.push({ kind: "placeholder", start: bad.start, end: Math.max(bad.end, bad.start + 1),
          msg: `Placeholder <code>${esc(m[0])}</code> does not match <code>placeholder</code>`, expected: bad.expected || [],
          context: ["placeholder"],
          hint: ["Placeholders are <code>{col}</code>, <code>{col%6}</code>, <code>{col%6+}</code> or <code>{col->table(from,to)}</code>.", "Q4"] });
      }
    }
    res.errors.sort((a, b) => a.start - b.start);
    const s = semantics(tokens);
    res.notes = s.notes; res.outline = s.outline;
    res.ms = performance.now() - t0;
    return res;
  }

  /* ------------------------------------------------------------ UI */
  const SNIPPETS = [
    ["checks beyond the grammar", `PREFIX ex:  <http://example.org/>
PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
PREFIX xsd: <http://www.w3.org/2001/XMLSchema#>

IRI CLASS ex:person(id int4, unit varchar)  ex:person/{id}

MAPPING
TARGET
    ex:person(id) ex:bio rdf:langString(bio) ;
        ex:born xsd:date@en(born) ;
        ex:knows ex:friend(friend) ;
        ex:address _:addr(id) .
    _:addr ex:city foaf:name .
SOURCE hr.people
`],
  ];
  const STARTS = ["document", "mapping", "classDecl", "block", "node"];
  const KEY = "mapping-language-playground";
  let built = false, timer = null, last = null;

  function lineCol(src, off) {
    const before = src.slice(0, off), line = before.split("\n").length;
    return { line, col: off - before.lastIndexOf("\n") };
  }
  function expectedChip(e) {
    if (e.startsWith("'")) return `<code class="pg-lit">${esc(e.slice(1, -1))}</code>`;
    return ruleByName.has(e) ? `<a class="ref rchip" href="#grammar/rule-${e}">${e}</a>` : `<code class="pg-tok">${e}</code>`;
  }
  const GROUPS = [[/^STRING_LITERAL_/, "string"], [/^(IRIREF|PNAME_LN|PNAME_NS)$/, "iri"], [/^(INTEGER|DECIMAL|DOUBLE)$/, "number"]];
  function groupExpected(list) {
    const kws = Object.values(KEYWORDS).map(k => `'${k}'`);
    if (kws.filter(k => list.includes(k)).length >= kws.length - 2 && list.includes("NAME"))
      list = list.filter(e => !kws.includes(e)).concat("keyword");
    const out = new Set();
    for (const e of list) {
      const g = GROUPS.find(([re]) => re.test(e));
      out.add(g ? g[1] : e);
    }
    const rank = e => e.startsWith("'") ? (/^'[A-Za-z]/.test(e) ? 0 : 2) : 1;
    return [...out].sort((a, b) => rank(a) - rank(b) || a.localeCompare(b));
  }
  function refLink(id) { return byId.has(id) ? refChip(id) : ""; }

  function build() {
    $("pg").innerHTML = `
      <div class="pg-bar">
        <h1>Playground</h1>
        <select id="pg-load"><option value="">Load…</option>
          <optgroup label="Examples">${DATA.examples.map(x => `<option value="ex:${x.file}">${esc(x.file)}</option>`).join("")}</optgroup>
          <optgroup label="What the grammar rejects">${DATA.invalid.map(x => `<option value="in:${x.file}">${esc(x.title)}</option>`).join("")}</optgroup>
          <optgroup label="Checks beyond the grammar">${SNIPPETS.map((s, i) => `<option value="sn:${i}">${esc(s[0])}</option>`).join("")}</optgroup>
          <option value="clear">Empty document</option></select>
        <label class="pg-start">start rule <select id="pg-start">${STARTS.map(s => `<option>${s}</option>`).join("")}</select></label>
        <span class="spacer"></span>
        <span class="gen">ANTLR parser generated from <a href="#grammar">MappingLanguage.g4</a> (${esc(DATA.grammar.title)})</span>
      </div>
      <div class="pg-body">
        <div class="ed" id="pg-ed">
          <div class="gutter"><pre id="pg-gut"></pre></div>
          <div class="code-area">
            <pre id="pg-hl" class="code-layer hlc"></pre><pre id="pg-marks" class="code-layer marks"></pre>
            <textarea id="pg-src" spellcheck="false" wrap="off" autocomplete="off" autocapitalize="off"></textarea>
          </div>
        </div>
        <aside id="pg-out"></aside>
      </div>`;
    const src = $("pg-src");
    const saved = JSON.parse(localStorage.getItem(KEY) || "null");
    src.value = saved ? saved.src : DATA.examples[0].text;
    $("pg-start").value = saved && STARTS.includes(saved.start) ? saved.start : "document";
    src.addEventListener("input", () => { paint(); schedule(); });
    src.addEventListener("scroll", sync);
    src.addEventListener("keydown", e => {
      if (e.key !== "Tab") return;
      e.preventDefault();
      src.setRangeText("    ", src.selectionStart, src.selectionEnd, "end");
      paint(); schedule();
    });
    $("pg-start").addEventListener("change", run);
    $("pg-load").addEventListener("change", e => {
      const v = e.target.value;
      if (!v) return;
      if (v === "clear") src.value = "";
      else if (v.startsWith("ex:")) src.value = DATA.examples.find(x => x.file === v.slice(3)).text;
      else if (v.startsWith("in:")) src.value = DATA.invalid.find(x => x.file === v.slice(3)).text;
      else src.value = SNIPPETS[+v.slice(3)][1];
      e.target.value = "";
      $("pg-start").value = "document";
      src.scrollTop = 0;
      paint(); run();
    });
    $("pg-out").addEventListener("click", e => {
      const el = e.target.closest("[data-pos]");
      if (!el) return;
      const [s, t] = el.dataset.pos.split(",").map(Number);
      src.focus();
      src.setSelectionRange(s, t);
      const { line } = lineCol(src.value, s);
      src.scrollTop = Math.max(0, (line - 4) * 21);
      sync();
    });
    built = true;
    paint(); run();
  }

  function sync() {
    const src = $("pg-src"), tr = `translate(${-src.scrollLeft}px, ${-src.scrollTop}px)`;
    $("pg-hl").style.transform = tr; $("pg-marks").style.transform = tr;
    $("pg-gut").style.transform = `translateY(${-src.scrollTop}px)`;
  }
  function paint() {
    const text = $("pg-src").value;
    $("pg-hl").innerHTML = colorize(text) + "\n ";
    marks(last && last.text === text ? last.res : null);
    sync();
  }
  function marks(res) {
    const text = $("pg-src").value;
    const lines = text.split("\n").length;
    const errLines = new Set(), noteLines = new Set();
    let ranges = [];
    if (res) {
      res.errors.forEach(e => { ranges.push({ ...e, cls: "" }); errLines.add(lineCol(text, e.start).line); });
      res.notes.forEach(n => { ranges.push({ ...n, cls: "w" }); noteLines.add(lineCol(text, n.start).line); });
    }
    ranges = ranges.filter(r => r.start <= text.length).sort((a, b) => a.start - b.start);
    let html = "", pos = 0;
    for (const r of ranges) {
      if (r.start < pos) continue;
      const end = Math.max(r.end, r.start + 1);
      html += esc(text.slice(pos, r.start)) + `<mark class="${r.cls}">${esc(text.slice(r.start, end).replace(/\n/g, " ") || " ")}</mark>`;
      pos = Math.min(end, text.length);
      if (end > text.length) pos = text.length;
    }
    $("pg-marks").innerHTML = html + esc(text.slice(pos)) + "\n ";
    let g = "";
    for (let i = 1; i <= lines; i++) g += `<span class="${errLines.has(i) ? "e" : noteLines.has(i) ? "n" : ""}">${i}</span>\n`;
    $("pg-gut").innerHTML = g;
  }
  function schedule() { clearTimeout(timer); timer = setTimeout(run, 160); }

  function run() {
    const text = $("pg-src").value, start = $("pg-start").value;
    localStorage.setItem(KEY, JSON.stringify({ src: text, start }));
    const res = check(text, start);
    last = { text, res };
    marks(res);
    const ed = $("pg-ed");
    ed.classList.toggle("bad", res.errors.length > 0);
    ed.classList.toggle("good", !res.errors.length);
    const at = off => { const { line, col } = lineCol(text, off); return `line ${line}, column ${col}`; };
    let html = "";
    if (!text.trim()) html += `<div class="pg-status"><span class="pg-icon">·</span><div><b>Empty</b><small>Type a mapping or load an example.</small></div></div>`;
    else if (!res.errors.length) {
      html += `<div class="pg-status ok"><span class="pg-icon">✓</span><div><b>Matches the grammar</b>
        <small>start rule <code>${esc(start)}</code> · ${res.tokens.length} tokens · ${res.ms.toFixed(1)} ms</small></div></div>`;
    } else {
      const e = res.errors[0];
      html += `<div class="pg-status bad"><span class="pg-icon">✗</span><div><b>${e.kind === "lex" ? "Lexical error" : "Does not match the grammar"}</b>
        <small><a href="javascript:void 0" data-pos="${e.start},${e.end}">${at(e.start)}</a>${res.errors.length > 1 ? ` · ${res.errors.length} errors` : ""}</small></div></div>`;
      for (const err of res.errors) {
        html += `<div class="pg-err"><p>${err.msg}${res.errors.length > 1 ? ` <a class="pg-loc" href="javascript:void 0" data-pos="${err.start},${err.end}">${at(err.start)}</a>` : ""}</p>`;
        if (err.hint) html += `<div class="d-box s-open"><small>Why</small>${err.hint[0]} ${refLink(err.hint[1])}</div>`;
        if (err.expected && err.expected.length) {
          const exp = groupExpected(err.expected);
          html += `<div class="pg-k">Expected one of</div><div class="pg-chips">${exp.slice(0, 24).map(expectedChip).join("")}${exp.length > 24 ? ` <span class="pg-more">+${exp.length - 24}</span>` : ""}</div>`;
        }
        if (err.context && err.context.length)
          html += `<div class="pg-k">While reading</div><div class="pg-chips">${err.context.slice(0, 8).map(c => `<a class="ref rchip" href="#grammar/rule-${c}">${esc(c)}</a>`).join("")}</div>`;
        html += `</div>`;
      }
    }
    if (res.notes.length) {
      html += `<div class="pg-k">Checks beyond the grammar <span class="pg-n">${res.notes.length}</span></div><ul class="pg-list">` +
        res.notes.map(n => `<li data-pos="${n.start},${n.end}"><span class="dot ${n.level === "i" ? "r-trig" : "s-leaning"}"></span>
          <span>${n.msg} ${refLink(n.ref)}</span><span class="pg-loc">${lineCol(text, n.start).line}</span></li>`).join("") + `</ul>`;
    }
    if (res.outline.length) {
      const icon = { class: "IRI CLASS", import: "IMPORT", mapping: "MAPPING" };
      html += `<div class="pg-k">Statements</div><ul class="pg-list">` + res.outline.map(o =>
        `<li data-pos="${o.tok.start},${o.tok.end}"><span class="pg-kw">${icon[o.kind]}</span><code>${esc(o.label)}</code><span class="pg-loc">${lineCol(text, o.tok.start).line}</span></li>`).join("") + `</ul>`;
    }
    if (res.tokens.length)
      html += `<details class="pg-tokens"><summary>Tokens (${res.tokens.length})</summary><div>` +
        res.tokens.slice(0, 600).map(t => `<span data-pos="${t.start},${t.end}"><i>${t.kind === "WORD" || t.kind === "PUNCT" ? "" : t.kind}</i><code>${esc(t.text.length > 30 ? t.text.slice(0, 30) + "…" : t.text)}</code></span>`).join("") + `</div></details>`;
    $("pg-out").innerHTML = html;
  }

  function show(arg) {
    if (!built) build();
    const pick = arg && (DATA.invalid.find(x => x.file === arg + ".map") || (/^snippet-\d+$/.test(arg) && { text: (SNIPPETS[+arg.slice(8)] || [])[1] }));
    if (pick && pick.text) {
      load(pick.text);
      history.replaceState(null, "", "#playground");
    }
  }
  function load(text) {
    if (!built) build();
    $("pg-src").value = text;
    $("pg-start").value = "document";
    paint(); run();
  }
  function selftest() {
    const all = [...DATA.examples.map(x => [x.file, x.text]), ...DATA.invalid.map(x => ["invalid/" + x.file, x.text]), ...SNIPPETS];
    return all.map(([name, text]) => {
      const r = check(text, "document");
      return { name, ok: !r.errors.length, errors: r.errors.map(e => e.msg.replace(/<[^>]+>/g, "") + " | hint " + (e.hint ? e.hint[1] : "-") + " | expected " + (e.expected || []).join(" ")),
        notes: r.notes.map(n => n.msg.replace(/<[^>]+>/g, "")), ms: Math.round(r.ms) };
    });
  }
  return { show, load, check, selftest };
})();

if (location.hash === "#selftest") document.addEventListener("DOMContentLoaded", () => {
  document.body.innerHTML = `<pre id="selftest">${esc(JSON.stringify(PG.selftest(), null, 1))}</pre>`;
});
