package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * Parsed {@code rr:subjectMap}.
 *
 * <p>Exactly one of {@code template}, {@code column}, {@code constantIri} is set
 * (enforced by {@link #of}); the others are {@code null}. {@code termType} is
 * either {@link TermType#IRI} (default) or {@link TermType#BLANK_NODE}.
 *
 * @param termType    {@link TermType#IRI} or {@link TermType#BLANK_NODE}
 * @param template    {@code rr:template} string; nullable
 * @param column      {@code rr:column} name; nullable
 * @param constantIri {@code rr:constant} IRI value (subject maps cannot have
 *                    constant literals); nullable
 * @param classes     IRIs from any {@code rr:class} statements
 * @param graphIri    IRI from {@code rr:graph} or {@code rr:graphMap[rr:constant]};
 *                    nullable (default graph)
 */
public record SubjectMap(TermType termType, String template, String column, String constantIri,
        List<String> classes, String graphIri)
{
    public SubjectMap
    {
        int sources = (template != null ? 1 : 0) + (column != null ? 1 : 0) + (constantIri != null ? 1 : 0);

        if(sources != 1)
            throw new IllegalArgumentException(
                    "SubjectMap requires exactly one of template/column/constantIri");

        if(termType != TermType.IRI && termType != TermType.BLANK_NODE)
            throw new IllegalArgumentException("SubjectMap termType must be IRI or BLANK_NODE, got " + termType);
    }
}
