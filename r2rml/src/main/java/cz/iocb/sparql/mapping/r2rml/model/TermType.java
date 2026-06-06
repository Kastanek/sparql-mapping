package cz.iocb.sparql.mapping.r2rml.model;

/**
 * R2RML {@code rr:termType} — IRI, Literal, or BlankNode.
 *
 * <p>Defaults per the R2RML spec: subject maps default to {@link #IRI}; object
 * maps default to {@link #LITERAL} when their term source is {@code rr:column}
 * or a literal constant, and to {@link #IRI} when the source is
 * {@code rr:template} or an IRI constant.
 */
public enum TermType
{
    IRI, LITERAL, BLANK_NODE
}
