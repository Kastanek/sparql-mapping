package cz.iocb.sparql.mapping.r2rml.model;

/**
 * The term type of a term map ({@code rr:termType}). A subject map generates IRIs unless it states otherwise; an
 * object map generates literals when it is column-valued or has a language tag or a datatype, and IRIs otherwise
 * (R2RML section 7.4). A constant has its own term type.
 */
public enum TermType
{
    IRI, LITERAL, BLANK_NODE
}
