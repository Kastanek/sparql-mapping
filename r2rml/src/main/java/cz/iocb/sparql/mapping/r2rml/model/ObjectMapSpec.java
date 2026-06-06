package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * Tagged union of object-map shapes the loader understands.
 */
public sealed interface ObjectMapSpec
{
    /**
     * Term-producing object map: column, template, or constant — combined with a
     * {@link TermType} and optional {@code rr:datatype} / {@code rr:language}.
     *
     * <p>Validation: exactly one of {@code template}, {@code column},
     * {@code constantIri}, {@code constantLiteralLex} is set;
     * {@code language != null} implies LITERAL term type and no explicit
     * {@code datatypeIri}.
     */
    record TermObject(TermType termType, String template, String column, String constantIri,
            String constantLiteralLex, String datatypeIri, String language) implements ObjectMapSpec
    {
        public TermObject
        {
            int sources = (template != null ? 1 : 0) + (column != null ? 1 : 0) + (constantIri != null ? 1 : 0)
                    + (constantLiteralLex != null ? 1 : 0);

            if(sources != 1)
                throw new IllegalArgumentException(
                        "TermObject requires exactly one of template/column/constantIri/constantLiteralLex");

            if(language != null && termType != TermType.LITERAL)
                throw new IllegalArgumentException("rr:language requires Literal term type");

            if(language != null && datatypeIri != null)
                throw new IllegalArgumentException("rr:language and rr:datatype are mutually exclusive");

            if(datatypeIri != null && termType != TermType.LITERAL)
                throw new IllegalArgumentException("rr:datatype requires Literal term type");
        }
    }

    /** {@code rr:objectMap [ rr:parentTriplesMap <#TM>; rr:joinCondition ... ]}. */
    record RefObject(String parentTriplesMapId, List<JoinCondition> joins) implements ObjectMapSpec {}
}
