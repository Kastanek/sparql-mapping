/*
 * Mapping language — grammar draft v0.2.
 *
 * The single source of the grammar: the Java parser, the design view's railroad diagrams and
 * its playground are all generated from this file. Prose and rationale are in
 * design/grammar.md, decisions in design/decisions/.
 *
 * Conventions read by design/tools/build_view.py:
 *   - a line "// ===== Title =====" starts a section (its prose is the "## Title" of grammar.md);
 *   - the comment line right above a rule tags it: "// new|changed|trig · D1 Q2 · note".
 *
 * The target part is TriG 1.2 from `block` down (https://www.w3.org/TR/rdf12-trig/), without
 * the constructs that create terms implicitly; see design/origins.md.
 */
grammar MappingLanguage;


// ===== Document =====

// new · Q1
document
    : statement* EOF
    ;

// new · Q1 Q18 Q9
statement
    : prefixDecl
    | baseDecl
    | importDecl
    | classDecl
    | overlapDecl
    | literalClassDecl
    | datatypeDecl
    | functionDecl
    | procedureDecl
    | viewDecl
    | mapping
    ;

// trig
prefixDecl
    : PREFIX PNAME_NS IRIREF
    ;

// trig
baseDecl
    : BASE IRIREF
    ;

// new · Q10
importDecl
    : IMPORT IRIREF
    ;


// ===== IRI classes =====

// new · D5 Q14
classDecl
    : IRI CLASS iri '(' parameter (',' parameter)* ')' classBody
    ;

// new · Q4 · each parameter once in the template (loader)
parameter
    : parameterName sqlType (PATTERN string)?
    ;

// new · Q16 · a placeholder names it, always unquoted
parameterName
    : NAME
    | 'a'
    | keyword
    ;

// new · Q5
classBody
    : template
    | enumBody
    | listBody
    | functionBody
    | javaBody
    ;

// new · Q3 Q4
template
    : IRI_TEMPLATE
    | PNAME_TEMPLATE
    ;

// new · Q5
enumBody
    : ENUM '{' enumEntry (',' enumEntry)* '}'
    ;

// new · Q5
enumEntry
    : string '->' iri
    ;

// new · Q5
listBody
    : IN sqlName '(' columnName ')'
    ;

// new · Q5
functionBody
    : FUNCTION sqlName MATCHING string sqlCheck?
    ;

// new · Q5 · GenericUserIriClass.SqlCheck; NEVER when left out
sqlCheck
    : CHECK IF NOT? MATCH
    ;

// new · Q5 Q25
javaBody
    : javaRef
    ;

// new · Q25 · string arguments appended to the constructor of the kind
javaRef
    : JAVA string ('(' string (',' string)* ')')?
    ;

// new · Q24
overlapDecl
    : OVERLAP iri ',' iri
    ;

// new · Q4 · parsed on its own, from each {…} of a template token
placeholder
    : '{' parameterName width? lookup? '}'
    ;

// new · Q4
width
    : WIDTH
    ;

// new · Q5
lookup
    : '->' sqlName '(' columnName ',' columnName ')'
    ;


// ===== Extensions =====

// new · Q23 Q25
literalClassDecl
    : LITERAL CLASS iri SUBSET OF classRef javaRef?
    ;

// new · Q22 Q25
datatypeDecl
    : DATATYPE iri sqlType javaRef
    ;

// new · Q20
functionDecl
    : FUNCTION iri '(' functionArguments? ')' RETURNS classRef NULLABLE? VOLATILE? AS sqlName
    ;

// new · Q20 · OPTIONAL makes the argument and all after it optional
functionArguments
    : classRef (',' classRef)* (',' OPTIONAL classRef (',' classRef)*)?
    | OPTIONAL classRef (',' classRef)*
    ;

// new · Q21
procedureDecl
    : PROCEDURE iri '(' (procedureParameter (',' procedureParameter)*)? ')' RETURNS procedureResults
      VOLATILE? (SPECIALIZED BY javaRef)? AS sqlName
    ;

// new · Q21 · in the order of the SQL function's arguments
procedureParameter
    : iri classRef ('=' constantTerm)?
    | FIXED classRef '=' constantTerm
    ;

// new · Q21 · a bare class when the SQL function returns the value itself, not a row
procedureResults
    : classRef
    | resultTerm
    | '(' iri resultTerm (',' iri resultTerm)* ')'
    ;

// new · Q21 Q7 · class(fields of the result row, or constants); alternatives for a result of several classes
resultTerm
    : mappedTerm ('|' mappedTerm)*
    ;

// new · Q14 Q6 Q27 · a class named in a signature
classRef
    : iri selector?
    ;

// new · Q21
constantTerm
    : iri
    | literal
    ;


// ===== Mappings =====

// new · D1 Q18 Q26 · SOURCE may be left out when the target maps no column
mapping
    : MAPPING iri? TARGET block+ (SOURCE source)?
    ;


// ===== Sources =====

// new · Q2 Q19 Q29 · DISTINCT never with JOIN: the engine removes duplicates per table only
source
    : DISTINCT? (tableRef (WHERE condition)? | SQL)
    | joinSource
    ;

// new · Q33 · JoinTableQuadMapping; the joins form a tree, each conjunct of WHERE names columns of one table (loader)
joinSource
    : tableRef (JOIN tableRef ON joinPair (AND joinPair)*)+ (WHERE condition)?
    ;

// new · Q32 Q19 · a VirtualTable with the facts the optimiser needs; SOURCE names it as a table
viewDecl
    : VIEW columnName AS SQL viewFact*
    ;

// new · Q32
viewFact
    : KEY columnList
    | NOT NULL columnList
    | FOREIGN KEY columnList REFERENCES sqlName columnList
    | MATERIALIZED
    ;

// new · Q32
columnList
    : '(' columnName (',' columnName)* ')'
    ;

// new · Q2 Q33 · an alias is never a keyword, so it cannot swallow WHERE, the LEFT of a LEFT JOIN or the next statement
tableRef
    : sqlName (AS? alias)?
    ;

// new · Q2 Q33
alias
    : NAME
    | 'a'
    | quotedName
    ;

// new · Q33
joinPair
    : columnRef '=' columnRef
    ;

// new · Q33 · Conditions: the loader brings it to a disjunction of conjunctions
condition
    : conjunction (OR conjunction)*
    ;

// new · Q33
conjunction
    : predicate (AND predicate)*
    ;

// new · Q33 Q7 · createIsNullCondition, createIsNotNullCondition, createAreEqualCondition, createAreNotEqualCondition; SQL is a boolean expression, not in a join (loader)
predicate
    : columnRef IS NOT? NULL
    | operand ('=' | '!=') operand
    | SQL
    | '(' condition ')'
    ;

// new · Q33
operand
    : columnRef
    | sqlConstant
    ;

// new · Q7 Q33 Q19 · SQL literals; a typed one in SQL's own form, int4 '2'; a string is read by SQL's rules
sqlConstant
    : INTEGER
    | DECIMAL
    | DOUBLE
    | 'true'
    | 'false'
    | SQL_BOOLEAN
    | sqlType? (STRING_LITERAL_SINGLE_QUOTE | SQL_STRING)
    ;


// ===== Target =====

// changed · D2
block
    : triplesOrGraph
    | wrappedGraph
    | GRAPH node wrappedGraph
    ;

// changed · D2
triplesOrGraph
    : node (wrappedGraph | predicateObjectList '.')
    | reifiedTriple predicateObjectList? '.'
    ;

// trig
wrappedGraph
    : '{' triplesBlock? '}'
    ;

// trig · a loop where TriG recurses: a graph of many triples would overflow the parser's stack
triplesBlock
    : triples ('.' triples)* '.'?
    ;

// changed · D2
triples
    : node predicateObjectList
    | reifiedTriple predicateObjectList?
    ;

// trig
predicateObjectList
    : verb objectList (';' (verb objectList)?)*
    ;

// trig
objectList
    : object annotation (',' object annotation)*
    ;

// changed · D3
verb
    : iri
    | mappedTerm
    | 'a'
    ;

// changed · D2
object
    : node
    | literal
    | tripleTerm
    | reifiedTriple
    ;

// changed · D2 Q17
annotation
    : (reifier annotationBlock?)*
    ;

// trig
annotationBlock
    : '{|' predicateObjectList '|}'
    ;

// changed · D2 Q17
reifier
    : '~' node
    ;

// changed · D2 Q17
reifiedTriple
    : '<<' (node | reifiedTriple) verb object reifier '>>'
    ;

// changed · D2
tripleTerm
    : '<<(' node verb ttObject ')>>'
    ;

// changed · D2
ttObject
    : node
    | literal
    | tripleTerm
    ;


// ===== Terms =====

// new
node
    : iri
    | blankNode
    | mappedTerm
    ;

// new · D3 Q14
mappedTerm
    : iri selector? arguments
    ;

// new · Q6 · which class takes which one: Q6 (loader)
selector
    : LANG_DIR
    | ZONE
    ;

// new · Q7
arguments
    : '(' argument (',' argument)* ')'
    ;

// new · Q7 Q30 · a column (qualified by the alias in a join), a constant, or an SQL expression; typed by the class
argument
    : columnRef
    | sqlConstant
    | SQL
    ;

// new · Q2 Q16
columnRef
    : (columnName '.')? columnName
    ;

// changed · Q8
blankNode
    : BLANK_NODE_LABEL arguments?
    ;

// new · Q16 · keywords may name columns too; true, false and distinct have to be quoted, as in SQL
columnName
    : NAME
    | 'a'
    | quotedName
    | keyword
    ;

// new · Q16 · read by SQL's rules: "" is a quote and a backslash is itself
quotedName
    : STRING_LITERAL_QUOTE
    | SQL_QUOTED_NAME
    ;

// new · Q16
sqlName
    : columnName ('.' columnName)?
    ;

// new · Q22 · int4, sachem.tautomer_mode, int4[]
sqlType
    : sqlName ('[' ']')*
    ;

// new · Q18 Q33 Q16 · contextual: reserved only where a statement starts; no DISTINCT, SOURCE DISTINCT t JOIN u would take it for a table, and no NULL, a = NULL would compare with a column
keyword
    : PREFIX | BASE | IMPORT | IRI | CLASS | PATTERN | ENUM | IN | FUNCTION | MATCHING | JAVA
    | MAPPING | TARGET | SOURCE | GRAPH
    | CHECK | IF | NOT | MATCH | OVERLAP | LITERAL | SUBSET | OF | DATATYPE | RETURNS | OPTIONAL
    | NULLABLE | VOLATILE | AS | PROCEDURE | FIXED | SPECIALIZED | BY
    | JOIN | ON | WHERE | AND | OR | IS
    | VIEW | KEY | FOREIGN | REFERENCES | MATERIALIZED
    | LEFT | RIGHT | FULL | INNER | OUTER | CROSS | NATURAL
    ;

// trig
iri
    : IRIREF
    | PNAME_LN
    | PNAME_NS
    ;

// trig
literal
    : string (LANG_DIR | '^^' iri)?
    | INTEGER
    | DECIMAL
    | DOUBLE
    | 'true'
    | 'false'
    ;

// trig
string
    : STRING_LITERAL_QUOTE
    | STRING_LITERAL_SINGLE_QUOTE
    | STRING_LITERAL_LONG_QUOTE
    | STRING_LITERAL_LONG_SINGLE_QUOTE
    ;


// ===== Keywords =====
// Case-insensitive, as TriG's PREFIX and GRAPH. 'a', 'true' and 'false' stay case-sensitive.

PREFIX   options { caseInsensitive = true; } : 'prefix';
BASE     options { caseInsensitive = true; } : 'base';
IMPORT   options { caseInsensitive = true; } : 'import';
IRI      options { caseInsensitive = true; } : 'iri';
CLASS    options { caseInsensitive = true; } : 'class';
PATTERN  options { caseInsensitive = true; } : 'pattern';
ENUM     options { caseInsensitive = true; } : 'enum';
IN       options { caseInsensitive = true; } : 'in';
FUNCTION options { caseInsensitive = true; } : 'function';
MATCHING options { caseInsensitive = true; } : 'matching';
JAVA     options { caseInsensitive = true; } : 'java';
MAPPING  options { caseInsensitive = true; } : 'mapping';
TARGET   options { caseInsensitive = true; } : 'target';
SOURCE   options { caseInsensitive = true; } : 'source';
DISTINCT options { caseInsensitive = true; } : 'distinct';
GRAPH    options { caseInsensitive = true; } : 'graph';
CHECK    options { caseInsensitive = true; } : 'check';
IF       options { caseInsensitive = true; } : 'if';
NOT      options { caseInsensitive = true; } : 'not';
MATCH    options { caseInsensitive = true; } : 'match';
OVERLAP  options { caseInsensitive = true; } : 'overlap';
LITERAL  options { caseInsensitive = true; } : 'literal';
SUBSET   options { caseInsensitive = true; } : 'subset';
OF       options { caseInsensitive = true; } : 'of';
DATATYPE options { caseInsensitive = true; } : 'datatype';
RETURNS  options { caseInsensitive = true; } : 'returns';
OPTIONAL options { caseInsensitive = true; } : 'optional';
NULLABLE options { caseInsensitive = true; } : 'nullable';
VOLATILE options { caseInsensitive = true; } : 'volatile';
AS       options { caseInsensitive = true; } : 'as';
PROCEDURE   options { caseInsensitive = true; } : 'procedure';
FIXED       options { caseInsensitive = true; } : 'fixed';
SPECIALIZED options { caseInsensitive = true; } : 'specialized';
BY       options { caseInsensitive = true; } : 'by';
JOIN     options { caseInsensitive = true; } : 'join';
ON       options { caseInsensitive = true; } : 'on';
WHERE    options { caseInsensitive = true; } : 'where';
AND      options { caseInsensitive = true; } : 'and';
OR       options { caseInsensitive = true; } : 'or';
IS       options { caseInsensitive = true; } : 'is';
NULL     options { caseInsensitive = true; } : 'null';
VIEW     options { caseInsensitive = true; } : 'view';
KEY      options { caseInsensitive = true; } : 'key';
FOREIGN  options { caseInsensitive = true; } : 'foreign';
REFERENCES   options { caseInsensitive = true; } : 'references';
MATERIALIZED options { caseInsensitive = true; } : 'materialized';

// SQL's words for joins the language does not have: tokens only so that none is taken for an alias (Q33).
LEFT     options { caseInsensitive = true; } : 'left';
RIGHT    options { caseInsensitive = true; } : 'right';
FULL     options { caseInsensitive = true; } : 'full';
INNER    options { caseInsensitive = true; } : 'inner';
OUTER    options { caseInsensitive = true; } : 'outer';
CROSS    options { caseInsensitive = true; } : 'cross';
NATURAL  options { caseInsensitive = true; } : 'natural';


// ===== Tokens =====

// new · Q4 · %n or %n+, n from 1 and without a sign
WIDTH
    : '%' [1-9] [0-9]* '+'?
    ;

// new · Q4 · an IRI with at least one placeholder
IRI_TEMPLATE
    : '<' (IRI_CHAR | PLACEHOLDER)* PLACEHOLDER (IRI_CHAR | PLACEHOLDER)* '>'
    ;

// new · Q4 · a prefixed name with at least one placeholder
PNAME_TEMPLATE
    : PNAME_NS (TPL_CHAR | '.')* PLACEHOLDER ((TPL_CHAR | '.' | PLACEHOLDER)* (TPL_CHAR | PLACEHOLDER))?
    ;

// new · Q6 · @Z lexes as LANG_DIR
ZONE
    : '@' [+-] [0-9] [0-9] ':' [0-9] [0-9]
    ;

// new · Q19 · raw text, no escapes
SQL
    : '$$' .*? '$$'
    ;

// trig
IRIREF
    : '<' IRI_CHAR* '>'
    ;

// trig
PNAME_NS
    : PN_PREFIX? ':'
    ;

// trig
PNAME_LN
    : PNAME_NS PN_LOCAL
    ;

// trig
BLANK_NODE_LABEL
    : '_:' (PN_CHARS_U | [0-9]) ((PN_CHARS | '.')* PN_CHARS)?
    ;

// trig
LANG_DIR
    : '@' [a-zA-Z]+ ('-' [a-zA-Z0-9]+)* ('--' [a-zA-Z]+)?
    ;

// trig
INTEGER
    : [+-]? [0-9]+
    ;

// trig
DECIMAL
    : [+-]? [0-9]* '.' [0-9]+
    ;

// trig
DOUBLE
    : [+-]? ([0-9]+ '.' [0-9]* EXPONENT | '.' [0-9]+ EXPONENT | [0-9]+ EXPONENT)
    ;

// trig
STRING_LITERAL_QUOTE
    : '"' (~["\\\r\n] | ECHAR | UCHAR)* '"'
    ;

// trig
STRING_LITERAL_SINGLE_QUOTE
    : '\'' (~['\\\r\n] | ECHAR | UCHAR)* '\''
    ;

// trig
STRING_LITERAL_LONG_SINGLE_QUOTE
    : '\'\'\'' (('\'' | '\'\'')? (~['\\] | ECHAR | UCHAR))* '\'\'\''
    ;

// trig
STRING_LITERAL_LONG_QUOTE
    : '"""' (('"' | '""')? (~["\\] | ECHAR | UCHAR))* '"""'
    ;

// new · Q16 · a quoted name that is no TriG string: "" or a backslash not before a quote; TriG's token wins on equal length
SQL_QUOTED_NAME
    : '"' (~["\\\r\n] | '\\' ~["\r\n] | '""')+ '"'
    ;

// new · Q19 · the same for an SQL string: 'O''Brien', 'App\Models'
SQL_STRING
    : '\'' (~['\\\r\n] | '\\' ~['\r\n] | '\'\'')+ '\''
    ;

// new · Q16 · TRUE, False: a constant in SQL, no RDF literal; 'true' and 'false' are TriG's
SQL_BOOLEAN
    : [Tt] [Rr] [Uu] [Ee]
    | [Ff] [Aa] [Ll] [Ss] [Ee]
    ;

// new · Q16 · after the keywords, which win on equal length
NAME
    : [A-Za-z_] [A-Za-z0-9_$]*
    ;

WS
    : [ \t\r\n]+ -> skip
    ;

COMMENT
    : '#' ~[\r\n]* -> skip
    ;

// new · Q4 · no < and no : so that a graph written without spaces, ex:g{<a><b><c>}, is no template
fragment PLACEHOLDER : '{' ~[{}<:\u0000- ]+ '}';
fragment TPL_CHAR    : PN_CHARS | ':' | '/' | '#' | '%';
fragment IRI_CHAR    : ~[\u0000- <>"{}|^`\\] | UCHAR;
fragment EXPONENT    : [eE] [+-]? [0-9]+;
fragment UCHAR       : '\\u' HEX HEX HEX HEX | '\\U' HEX HEX HEX HEX HEX HEX HEX HEX;
fragment ECHAR       : '\\' [tbnrf"'\\];
fragment PN_CHARS_BASE
    : [A-Z] | [a-z] | [À-Ö] | [Ø-ö] | [ø-˿] | [Ͱ-ͽ]
    | [Ϳ-῿] | [‌-‍] | [⁰-↏] | [Ⰰ-⿯] | [、-퟿]
    | [豈-﷏] | [ﷰ-�] | [\u{10000}-\u{EFFFF}]
    ;
fragment PN_CHARS_U  : PN_CHARS_BASE | '_';
fragment PN_CHARS    : PN_CHARS_U | '-' | [0-9] | '·' | [̀-ͯ] | [‿-⁀];
fragment PN_PREFIX   : PN_CHARS_BASE ((PN_CHARS | '.')* PN_CHARS)?;
fragment PN_LOCAL    : (PN_CHARS_U | ':' | [0-9] | PLX) ((PN_CHARS | '.' | ':' | PLX)* (PN_CHARS | ':' | PLX))?;
fragment PLX         : PERCENT | PN_LOCAL_ESC;
fragment PERCENT     : '%' HEX HEX;
fragment HEX         : [0-9] | [A-F] | [a-f];
fragment PN_LOCAL_ESC: '\\' [_~.\-!$&'()*+,;=/?#@%];
