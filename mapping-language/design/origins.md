# Where the syntax comes from

Every construct of the language, what it was taken from and how it was changed. The target
is [TriG 1.2](https://www.w3.org/TR/rdf12-trig/) (W3C Working Draft, 2026-11-26), listed
production by production with the numbers of its section 4.5; there is no [42]. The frame of
a mapping comes from [Ontop](https://ontop-vkg.org/guide/advanced/mapping-language.html).
Classes applied to columns, and sources that name tables, are closest to
[Virtuoso](https://docs.openlinksw.com/virtuoso/rdfviewquadmapatternsvalueandiriclasses/).
What none of them has follows SQL or the engine.

One rule decides about TriG: a production goes if it creates a term nobody wrote, as no row
of the source could say which term it is. Where a term may stand, a mapped term may stand too.

Sources after *cf.* (dashed in the design view) are only similar: the design did not start from
them.

<!--
Read by tools/build_view.py. An entry is a "###" heading, then a line
`verdict` · sources · rules `a`, `b` · decisions, then one line with the change, then
code blocks named by their source (trig, ontop, virtuoso, sql, r2rml, map) and the reasons.
-->

## Target

### [1] trigDoc

`replaced` · TriG · rules `document`, `mapping` · [Q1](decisions/q01-document-structure.md)

The document is a sequence of our statements; a target is one or more `block`s.

```trig
trigDoc ::= (directive | block)*
```

### [2] block

`changed` · TriG · rules `block` · [D2](decisions/d02-trig-target.md)

`triples2` is gone, and the name of a graph may be a mapped term.

```trig
block ::= triplesOrGraph | wrappedGraph | triples2 | "GRAPH" labelOrSubject wrappedGraph
```

```map
GRAPH ex:dept(dept) { ex:person(id) a ex:Person . }
```

A graph has to be named by an IRI; the loader checks the class. What `GRAPH` means for the
default graph is [an entry of its own](#default-graph).

### [3] triplesOrGraph

`changed` · TriG · rules `triplesOrGraph` · [D2](decisions/d02-trig-target.md)

Only the term: `node` instead of `labelOrSubject`.

```trig
triplesOrGraph ::= labelOrSubject (wrappedGraph | predicateObjectList '.')
                 | reifiedTriple predicateObjectList? '.'
```

### [4] triples2

`dropped` · TriG · [D2](decisions/d02-trig-target.md)

Both alternatives start with a term nobody wrote.

```trig
triples2 ::= blankNodePropertyList predicateObjectList? '.' | collection predicateObjectList '.'
```

### [5] wrappedGraph

`kept` · TriG · rules `wrappedGraph`

As in TriG.

```trig
wrappedGraph ::= '{' triplesBlock? '}'
```

### [6] triplesBlock

`kept` · TriG · rules `triplesBlock`

The same language, written as a loop.

```trig
triplesBlock ::= triples ('.' triplesBlock?)?
```

TriG recurses, and a graph of many triples would overflow the parser's stack.

### [7] labelOrSubject

`replaced` · TriG · rules `node` · [D3](decisions/d03-mapped-terms.md)

One rule, `node`, for every place where TriG has an IRI or a blank node.

```trig
labelOrSubject ::= iri | BlankNode
```

`node` adds the mapped term. The position decides which classes may stand there: an IRI for a
graph or a predicate, an IRI or a blank node for a subject.

### [8] directive

`replaced` · TriG · rules `statement` · [Q1](decisions/q01-document-structure.md)

`PREFIX` and `BASE` are two of our statements.

```trig
directive ::= prefixID | base | version | sparqlPrefix | sparqlBase | sparqlVersion
```

### [9] prefixID, [10] base

`dropped` · TriG

The form with `@` and a final dot is not supported; there is one way to write a prefix.

```trig
prefixID ::= '@prefix' PNAME_NS IRIREF '.'
base     ::= '@base' IRIREF '.'
```

### [11] version, [14] sparqlVersion, [15] VersionSpecifier

`dropped` · TriG

Left out. No decision records why yet.

```trig
version          ::= '@version' VersionSpecifier '.'
sparqlVersion    ::= "VERSION" VersionSpecifier
VersionSpecifier ::= STRING_LITERAL_QUOTE | STRING_LITERAL_SINGLE_QUOTE
```

### [12] sparqlPrefix, [13] sparqlBase

`kept` · TriG · rules `prefixDecl`, `baseDecl` · [Q10](decisions/q10-files-and-imports.md)

Written as in TriG, in any case of letters, but holds in the whole file.

```trig
sparqlPrefix ::= "PREFIX" PNAME_NS IRIREF
sparqlBase   ::= "BASE" IRIREF
```

### [16] triples

`changed` · TriG · rules `triples` · [D2](decisions/d02-trig-target.md)

The alternative that starts with `[ … ]` is gone.

```trig
triples ::= subject predicateObjectList
          | blankNodePropertyList predicateObjectList?
          | reifiedTriple predicateObjectList?
```

### [17] predicateObjectList

`kept` · TriG · rules `predicateObjectList`

As in TriG: `;` repeats the subject.

```trig
predicateObjectList ::= verb objectList (';' (verb objectList)?)*
```

### [18] objectList

`kept` · TriG · rules `objectList`

As in TriG: `,` repeats the subject and the predicate.

```trig
objectList ::= object annotation (',' object annotation)*
```

### [19] verb, [21] predicate

`changed` · TriG · rules `verb` · [D3](decisions/d03-mapped-terms.md)

A predicate may be a mapped term.

```trig
verb      ::= predicate | 'a'
predicate ::= iri
```

```map
ex:person(id) ex:rel(kind) ex:person(other) .
```

Its class has to be an IRI class; the loader checks it.

### [20] subject

`changed` · TriG · rules `node` · [D2](decisions/d02-trig-target.md), [D3](decisions/d03-mapped-terms.md)

No collection; a mapped term instead.

```trig
subject ::= iri | BlankNode | collection
```

### [22] object

`changed` · TriG · rules `object` · [D2](decisions/d02-trig-target.md), [D3](decisions/d03-mapped-terms.md)

No `[ … ]` and no collection; a mapped term instead.

```trig
object ::= iri | BlankNode | collection | blankNodePropertyList
         | literal | tripleTerm | reifiedTriple
```

```map
ex:person(id) ex:age xsd:int(age) ; ex:source "HR" .
```

### [23] literal, [26] NumericLiteral, [27] RDFLiteral, [28] BooleanLiteral

`kept` · TriG · rules `literal`

Constants are written as in TriG; four productions are one rule.

```trig
literal        ::= RDFLiteral | NumericLiteral | BooleanLiteral
NumericLiteral ::= INTEGER | DECIMAL | DOUBLE
RDFLiteral     ::= String (LANG_DIR | ('^^' iri))?
BooleanLiteral ::= 'true' | 'false'
```

### [24] blankNodePropertyList

`dropped` · TriG · [D2](decisions/d02-trig-target.md), [Q8](decisions/q08-blank-nodes.md)

`[ … ]` is a fresh blank node, and no column says which one it is.

```trig
blankNodePropertyList ::= '[' predicateObjectList ']'
```

```map
ex:person(id) ex:address _:addr(id) .      # instead of ex:address [ ex:city … ]
_:addr(id)    ex:city    xsd:string(city) .
```

### [25] collection

`dropped` · TriG · [D2](decisions/d02-trig-target.md)

`( … )` is one fresh blank node for every element.

```trig
collection ::= '(' object* ')'
```

It also frees the bracket: `(` after a name can only start the arguments of a mapped term.

### [29] String

`kept` · TriG · rules `string`

As in TriG, with its four kinds of quotes.

```trig
String ::= STRING_LITERAL_QUOTE | STRING_LITERAL_SINGLE_QUOTE
         | STRING_LITERAL_LONG_SINGLE_QUOTE | STRING_LITERAL_LONG_QUOTE
```

### [30] iri, [31] PrefixedName

`kept` · TriG · rules `iri`

As in TriG; two productions are one rule.

```trig
iri          ::= IRIREF | PrefixedName
PrefixedName ::= PNAME_LN | PNAME_NS
```

### [32] BlankNode

`changed` · TriG, Google Doc · cf. Ontop · rules `blankNode` · [Q8](decisions/q08-blank-nodes.md)

`[]` is gone; a label may take a column.

```trig
BlankNode ::= BLANK_NODE_LABEL | ANON
```

```ontop
target _:{id} a ex:Address .
```

```map
_:dataset  a ex:Dataset .     # one node for all rows
_:addr(id) a ex:Address .     # one node per value of id
```

The label names the segment, so the same label means the same nodes in every file.

### [33] reifier

`changed` · TriG · rules `reifier` · [D2](decisions/d02-trig-target.md), [Q17](decisions/q17-explicit-reifiers.md)

The node after `~` has to be written.

```trig
reifier ::= '~' (iri | BlankNode)?
```

```map
ex:person(id) ex:worksOn ex:project(no) ~ _:a(id) .
```

A bare `~` is a fresh blank node.

### [34] reifiedTriple

`changed` · TriG · rules `reifiedTriple` · [D2](decisions/d02-trig-target.md), [Q17](decisions/q17-explicit-reifiers.md)

The reifier has to be written.

```trig
reifiedTriple ::= '<<' rtSubject verb rtObject reifier? '>>'
```

```map
<< ex:person(person) ex:worksOn ex:project(no) ~ _:a(id) >> ex:since xsd:date(start) .
```

Without one the reifier is a fresh blank node.

### [35] rtSubject, [36] rtObject

`replaced` · TriG · rules `reifiedTriple`, `object` · [D3](decisions/d03-mapped-terms.md)

`node` or a reified triple for the subject, `object` for the object.

```trig
rtSubject ::= iri | BlankNode | reifiedTriple
rtObject  ::= iri | BlankNode | literal | tripleTerm | reifiedTriple
```

Without collections our `object` is exactly `rtObject` with the mapped term, so one rule serves both.

### [37] tripleTerm

`changed` · TriG · rules `tripleTerm` · [D2](decisions/d02-trig-target.md)

Its parts may be mapped terms; the form stays.

```trig
tripleTerm ::= '<<(' ttSubject verb ttObject ')>>'
```

```map
ex:claim(id) ex:states <<( ex:person(id) ex:memberOf ex:dept(dept) )>> .
```

A triple term is a value and creates no node, so nothing had to go.

### [38] ttSubject, [39] ttObject

`changed` · TriG · rules `ttObject`, `node` · [D3](decisions/d03-mapped-terms.md)

A mapped term may stand in both.

```trig
ttSubject ::= iri | BlankNode
ttObject  ::= iri | BlankNode | literal | tripleTerm
```

### [40] annotation

`changed` · TriG · rules `annotation` · [D2](decisions/d02-trig-target.md), [Q17](decisions/q17-explicit-reifiers.md)

A block may stand only right after a reifier.

```trig
annotation ::= (reifier | annotationBlock)*
```

```map
ex:person(id) ex:worksOn ex:project(no) ~ _:a(id) {| ex:since xsd:date(start) |} .
```

A block on its own would get a fresh blank node.

### [41] annotationBlock

`kept` · TriG · rules `annotationBlock`

As in TriG.

```trig
annotationBlock ::= '{|' predicateObjectList '|}'
```

### [43]–[58], [60]–[68] terminals

`kept` · TriG · rules `IRIREF`, `PNAME_NS`, `PNAME_LN`, `BLANK_NODE_LABEL`, `LANG_DIR`, `INTEGER`, `DECIMAL`, `DOUBLE`, `STRING_LITERAL_QUOTE`, `STRING_LITERAL_SINGLE_QUOTE`, `STRING_LITERAL_LONG_SINGLE_QUOTE`, `STRING_LITERAL_LONG_QUOTE`

IRIs, prefixed names, labels, language tags, numbers and strings are TriG's.

### [59] ANON

`dropped` · TriG · [D2](decisions/d02-trig-target.md)

`[]` is a fresh blank node.

```trig
ANON ::= '[' WS* ']'
```

### Default graph

`changed` · TriG, engine · [Q28](decisions/q28-default-graph.md)

A triple in `GRAPH g { … }` is in the default graph too.

```map
MAPPING TARGET GRAPH ex:hr { ex:person(id) a ex:Person . } SOURCE hr.people
# SELECT * { ?p a ex:Person } finds it
```

In TriG only what stands outside `GRAPH` is in the default graph. The engine's default is the
union of all graphs, so that a query need not know them.

## Mapped terms

### Class applied to columns

`replaced` · Ontop, Google Doc · cf. Virtuoso · rules `mappedTerm`, `arguments` · [D3](decisions/d03-mapped-terms.md)

Ontop's template at the use became the name of a class with columns.

```ontop
target ex:person/{id} foaf:name {name}^^xsd:string .
```

```virtuoso
ex:person (people.ID) foaf:name people.NAME .
```

```map
ex:person(id) foaf:name xsd:string(name) .
```

A template cannot say which of the engine's classes is meant: `xsd:date` alone has several.
The Google Doc proposes the form with a name; Virtuoso writes IRIs the same way and leaves a
literal as a bare column.

### Literal classes without a declaration

`replaced` · Ontop, Google Doc · rules `mappedTerm` · [D4](decisions/d04-builtin-literals.md), [Q14](decisions/q14-class-names.md)

`{name}^^xsd:string` became `xsd:string(name)`; the class is named by its datatype.

```ontop
{name}^^xsd:string
```

```map
xsd:string(name)
```

A class name is an IRI resolved by `PREFIX`, not an opaque name as in the Google Doc.

### Selector for language and time zone

`changed` · Google Doc, TriG · cf. Ontop · rules `selector`, `ZONE` · [Q6](decisions/q06-parametrised-literals.md)

TriG's `"text"@en` moved behind the name of a class; a time zone is new.

```trig
"text"@en
```

```ontop
{bio}@en
```

```map
rdf:langString@en(bio)     # every row in English
rdf:langString(bio, tag)   # the language from a column
xsd:date@+01:00(born)      # every row in this zone
```

Ontop takes only a constant language. Here the tag and the zone may come from a column.

### Classes with no datatype of their own

`new` · OWL 2, RDF, engine · rules `classRef` · [Q27](decisions/q27-special-class-names.md)

Existing IRIs name them: `rdf:PlainLiteral`, `rdfs:Resource`, `rdfs:Resource@iri`.

```map
ex:person(id) ex:homepage rdfs:Resource@iri(homepage) .   # a column of full IRIs
```

### Constants and expressions as arguments

`new` · SQL · rules `argument`, `sqlConstant`, `SQL_STRING`, `SQL_BOOLEAN` · [Q7](decisions/q07-constant-arguments.md)

Besides a column, an argument may be a constant or SQL in `$$ … $$`.

```map
ontology:resource(7, chebi)
xsd:string($$ coalesce(pref_name, chembl_id) $$)
```

The Google Doc leans to columns only. Without this the source would have to become SQL and
lose the facts of its table.

### Column names

`new` · SQL · rules `columnRef`, `columnName`, `quotedName`, `SQL_QUOTED_NAME`, `NAME`, `sqlName`, `sqlType`, `keyword` · [Q16](decisions/q16-column-names.md)

As in SQL: bare names fold to lower case, quoted ones are exact.

```map
xsd:string("First Name")
```

A keyword may name a column, so existing schemas need no quotes.

### NULL in a term

`new` · R2RML · [Q13](decisions/q13-partial-null.md)

As in R2RML: a triple whose term lacks a value is left out, the other triples of the row stay.

## IRI classes

### IRI CLASS

`new` · Google Doc · cf. Virtuoso · rules `classDecl`, `classBody`, `parameter`, `parameterName` · [D5](decisions/d05-iri-classes-aside.md), [Q18](decisions/q18-keywords.md)

A class is declared once, with typed columns, and used by name. Ontop repeats the template at every use.

```virtuoso
create iri class ex:person "http://example.org/person/%d" (in id integer not null) .
```

```map
IRI CLASS ex:person(id int4)  ex:person/{id}
```

The keywords are the engine's term and Virtuoso's; the name before the type is SQL's order,
which the Google Doc asks for. Two templates written at two places would be two disjoint
classes, and a join of them would find nothing.

### Template

`changed` · Ontop, R2RML, Google Doc · cf. Virtuoso · rules `template`, `IRI_TEMPLATE`, `PNAME_TEMPLATE`, `placeholder` · [Q3](decisions/q03-template-iri-class.md), [Q4](decisions/q04-placeholder-syntax.md)

`{column}` as in Ontop and R2RML, but only inside a class, and it has to be readable backwards.

```ontop
target ex:project/{dept}/{no} a ex:Project .
```

```virtuoso
create iri class ex:project "http://example.org/project/%s/%d"
    (in dept varchar not null, in no integer not null) .
```

```map
IRI CLASS ex:project(dept varchar, no int4)  ex:project/{dept}/{no}
```

Some text has to separate two placeholders, or `1|23` and `12|3` give one IRI; Virtuoso warns
of the same with `%s%s`. Values are inserted as they are, while Ontop and R2RML
percent-encode them.

### Width

`new` · Google Doc · rules `width`, `WIDTH` · [Q4](decisions/q04-placeholder-syntax.md)

`{id%6}` pads to exactly six digits, `{id%6+}` to at least six.

```map
IRI CLASS ex:person(id int4)  ex:person/{id%6}
```

### PATTERN

`new` · engine · rules `parameter` · [Q4](decisions/q04-placeholder-syntax.md)

A regular expression for the values of a string column.

```map
IRI CLASS ex:dept(code varchar PATTERN "[A-Z]{2,4}")  ex:dept/{code}
```

### Lookup in a table

`new` · engine · rules `lookup` · [Q4](decisions/q04-placeholder-syntax.md)

The text of the IRI is found in another table (`MapUserIriClass`).

```map
IRI CLASS ex:country(id int4)  <http://www.wikidata.org/entity/{id->geo.countries(id,qid)}>
```

### ENUM and IN

`new` · engine · rules `enumBody`, `enumEntry`, `listBody` · [Q5](decisions/q05-other-iri-classes.md)

A list of values with their IRIs, or a column of a table that holds the IRIs.

```map
IRI CLASS ex:role(code varchar)  ENUM { 'dev' -> ex:Developer, 'mgr' -> ex:Manager }
IRI CLASS ex:term(iri varchar)   IN onto.terms(iri)
```

### FUNCTION … MATCHING

`new` · engine · cf. Virtuoso · rules `functionBody`, `sqlCheck` · [Q5](decisions/q05-other-iri-classes.md)

SQL functions compose the IRI and read it back.

```virtuoso
create iri class ex:pair using
    function DB.DBA.PAIR_IRI (in x integer) returns varchar,
    function DB.DBA.PAIR_IRI_INVERSE (in iri varchar) returns integer .
```

```map
IRI CLASS ex:pair(x int4)
    FUNCTION chem.pair_iri MATCHING "http://example\\.org/pair/[0-9]+"
```

Virtuoso names both functions. The engine finds the inverse by its name, so only one is
written, with a regular expression that says which IRIs belong to the class.

### JAVA

`new` · Google Doc · rules `javaBody`, `javaRef` · [Q5](decisions/q05-other-iri-classes.md), [Q25](decisions/q25-java-references.md)

A Java class for what nothing above can express.

```map
IRI CLASS ex:mine(x int2, y int4)  JAVA "com.example.MyClass"("http://example.org/my/")
```

### OVERLAP

`new` · engine · cf. Virtuoso · rules `overlapDecl` · [Q24](decisions/q24-class-overlaps.md)

Classes are disjoint unless a statement says otherwise.

```virtuoso
make ex:employee subclass of ex:person .
```

```map
OVERLAP ex:employee, ex:person
```

Virtuoso takes classes for disjoint as well and declares the exceptions as subclasses. The
engine knows only that two classes may share an IRI, whichever way.

## Mapping and source

### MAPPING, TARGET, SOURCE

`changed` · Ontop, Google Doc · rules `mapping` · [D1](decisions/d01-ontop-like-mapping.md), [Q18](decisions/q18-keywords.md)

Ontop's three fields; the id may be left out.

```ontop
mappingId people
target    ex:person/{id} a foaf:Person .
source    SELECT id FROM hr.people
```

```map
MAPPING ex:people
TARGET  ex:person(id) a foaf:Person .
SOURCE  hr.people
```

An id nobody refers to is only work. The blank line that Ontop needs between two mappings is
not needed, as every statement starts with a keyword.

### Table with an alias and a condition

`replaced` · Ontop, SQL · cf. Virtuoso · rules `source`, `tableRef`, `alias`, `condition`, `conjunction`, `predicate`, `operand` · [Q2](decisions/q02-sources.md), [Q33](decisions/q33-joins-and-conditions.md)

Ontop's `SELECT` became the name of a table, as Virtuoso has it, with SQL's words.

```ontop
source SELECT id, name FROM hr.people WHERE active = 1
```

```virtuoso
from HR.DBA.PEOPLE as p
where (^{p.}^.ACTIVE = 1)
```

```map
SOURCE hr.people p WHERE p.active = 1
SOURCE hr.people WHERE $$ name LIKE 'A%' $$     # a condition the engine has no form for
```

The engine then knows the keys of the table and can drop needless joins. Ontop gets there by
parsing simple `SELECT`s, and Virtuoso by naming tables. We name them too, so no SQL parser
is needed. The Google Doc writes the source as a `SELECT`, so this is for the supervisor to
approve.

### JOIN … ON

`new` · SQL · cf. Virtuoso · rules `joinSource`, `joinPair` · [Q33](decisions/q33-joins-and-conditions.md)

SQL's join, only on equal columns.

```virtuoso
from HR.DBA.PEOPLE as p
from HR.DBA.DEPTS as d
where (^{p.}^.DEPT = ^{d.}^.CODE)
```

```map
SOURCE hr.people p JOIN hr.depts d ON p.dept = d.code
```

Virtuoso has no word for a join: it is an equality in `where`. The engine keeps joins and
conditions apart, and so does the syntax. SQL's outer joins are a syntax error; they are written
as SQL.

### SQL in $$ … $$

`changed` · Ontop, SQL · rules `SQL`, `source` · [Q2](decisions/q02-sources.md), [Q19](decisions/q19-sql-quoting.md)

Any query, as in Ontop, between PostgreSQL's dollar quotes.

```ontop
source SELECT dept, count(*) AS n FROM hr.people GROUP BY dept
```

```map
SOURCE $$ SELECT dept, count(*) AS n FROM hr.people GROUP BY dept $$
```

The query is a virtual table without keys. The same happens in Ontop with a query its parser
does not know, only there the text does not show it.

### VIEW with keys

`new` · SQL, engine · rules `viewDecl`, `viewFact`, `columnList` · [Q32](decisions/q32-views.md)

SQL with a name and the facts the engine cannot see.

```map
VIEW dept_sizes AS $$ SELECT dept, count(*) AS n FROM hr.people GROUP BY dept $$
    KEY (dept)
    FOREIGN KEY (dept) REFERENCES hr.depts (code)
```

The words are those of SQL's `CREATE VIEW` and `CREATE TABLE`; the content is the engine's
`VirtualTableDefinition`.

### DISTINCT

`new` · SQL, engine · rules `source` · [Q29](decisions/q29-duplicate-triples.md)

The author asks for it; the loader warns where triples may repeat.

```map
MAPPING TARGET ex:dept(dept) a ex:Dept . SOURCE DISTINCT hr.people
```

### Mapping without a source

`new` · own · rules `mapping` · [Q26](decisions/q26-constant-mappings.md)

`SOURCE` is left out when the target holds only constants.

```map
MAPPING TARGET ex:dataset a ex:Dataset .
```

## Document

### Statements instead of sections

`replaced` · Ontop, TriG, Google Doc · cf. Virtuoso · rules `document`, `statement` · [Q1](decisions/q01-document-structure.md)

Ontop's sections became statements in any order.

```ontop
[PrefixDeclaration]
ex: http://example.org/

[MappingDeclaration] @collection [[
…
]]
```

```map
PREFIX ex: <http://example.org/>
IRI CLASS ex:person(id int4)  ex:person/{id}
MAPPING TARGET ex:person(id) a ex:Person . SOURCE hr.people
```

The Google Doc leaves both open and names Virtuoso, whose mapping is a series of commands.
Each statement starts with a keyword, so none needs a terminator.

### IMPORT

`new` · Google Doc · rules `importDecl` · [Q10](decisions/q10-files-and-imports.md), [Q11](decisions/q11-endpoint-prefixes.md)

A large mapping is split into files that share their classes.

```map
IMPORT <classes.map>
```

A prefix holds in its file only, but in the whole of it: in TriG it holds from its line on and may
be redefined, here two IRIs for one prefix are an error. Those of the first document are also the
endpoint's.

## Extensions

### FUNCTION

`new` · SQL, engine · rules `functionDecl`, `functionArguments`, `classRef` · [Q20](decisions/q20-functions.md)

The head of SQL's `CREATE FUNCTION`, with classes instead of types.

```sql
CREATE FUNCTION repeat(text, integer) RETURNS text …
```

```map
FUNCTION sql:repeat(xsd:string, xsd:int) RETURNS xsd:string AS pg_catalog.repeat
```

### PROCEDURE

`new` · SQL, engine · rules `procedureDecl`, `procedureParameter`, `procedureResults`, `resultTerm`, `constantTerm` · [Q21](decisions/q21-procedures.md)

A function that returns rows; parameters and results are named by IRIs, as a query names them.

```map
PROCEDURE ex:search(ex:query xsd:string, ex:limit xsd:integer = 10)
    RETURNS (ex:person ex:person(id), ex:score xsd:double(score)) AS hr.search
```

### DATATYPE

`new` · engine · rules `datatypeDecl` · [Q22](decisions/q22-user-datatypes.md)

A PostgreSQL type as an RDF datatype (`UserDatatype`).

```map
DATATYPE ex:intarray int4[] JAVA "cz.iocb.sparql.example.IntArrayDatatype"
```

### LITERAL CLASS … SUBSET OF

`new` · engine · rules `literalClassDecl` · [Q23](decisions/q23-subset-literal-classes.md)

Strings that never meet, such as molfiles and names (`SubsetLiteralClass`).

```map
LITERAL CLASS ex:molfile SUBSET OF xsd:string
```
