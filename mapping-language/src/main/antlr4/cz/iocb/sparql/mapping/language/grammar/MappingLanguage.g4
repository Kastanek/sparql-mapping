/*
 * Mapping language — grammar draft v0.1.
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
 * the constructs that create terms implicitly; see design/trig-derivation.md.
 */
grammar MappingLanguage;


// ===== Document =====

// new · Q1
document
    : statement* EOF
    ;

// new · Q1 Q18
statement
    : prefixDecl
    | baseDecl
    | importDecl
    | classDecl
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

// new · Q4
parameter
    : columnName sqlName (PATTERN string)?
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
    : FUNCTION sqlName MATCHING string
    ;

// new · Q5
javaBody
    : JAVA string
    ;

// new · Q4 · parsed on its own, from each {…} of a template token
placeholder
    : '{' columnName width? lookup? '}'
    ;

// new · Q4
width
    : '%' INTEGER '+'?
    ;

// new · Q5
lookup
    : '->' sqlName '(' columnName ',' columnName ')'
    ;


// ===== Mappings =====

// new · D1 Q18
mapping
    : MAPPING iri? TARGET block+ SOURCE source
    ;

// new · Q2 Q19
source
    : DISTINCT? (sqlName | SQL)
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

// trig
triplesBlock
    : triples ('.' triplesBlock?)?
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

// changed · Q17
annotation
    : (reifier annotationBlock?)*
    ;

// trig
annotationBlock
    : '{|' predicateObjectList '|}'
    ;

// changed · Q17
reifier
    : '~' node
    ;

// changed · Q17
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

// new · Q6 Q15
selector
    : LANG_DIR
    | ZONE
    ;

// new · Q7
arguments
    : '(' columnName (',' columnName)* ')'
    ;

// changed · Q8
blankNode
    : BLANK_NODE_LABEL arguments?
    ;

// new · Q16 · keywords may name columns too
columnName
    : NAME
    | STRING_LITERAL_QUOTE
    | keyword
    ;

// new · Q16
sqlName
    : columnName ('.' columnName)?
    ;

// new · Q18 · contextual: reserved only where a statement starts
keyword
    : PREFIX | BASE | IMPORT | IRI | CLASS | PATTERN | ENUM | IN | FUNCTION | MATCHING | JAVA
    | MAPPING | TARGET | SOURCE | DISTINCT | GRAPH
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


// ===== Tokens =====

// new · Q4 · an IRI with at least one placeholder
IRI_TEMPLATE
    : '<' (IRI_CHAR | PLACEHOLDER)* PLACEHOLDER (IRI_CHAR | PLACEHOLDER)* '>'
    ;

// new · Q4 · a prefixed name with at least one placeholder
PNAME_TEMPLATE
    : PNAME_NS (TPL_CHAR | '.')* PLACEHOLDER ((TPL_CHAR | '.' | PLACEHOLDER)* (TPL_CHAR | PLACEHOLDER))?
    ;

// new · Q15 · @Z lexes as LANG_DIR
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

fragment PLACEHOLDER : '{' ~[{}"\u0000- ]+ '}';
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
