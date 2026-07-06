package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * The two forms an R2RML object map can take: a {@link TermObject}
 * that generates a value, or a {@link RefObject} that reuses another triples
 * map's subjects. Kept as separate records because the shapes share no fields.
 */
public sealed interface ObjectMapSpec
{
    /**
     * Term map in the object position: the object term comes from
     * exactly one of a template, column, or constant. {@link TermType} says whether it's an IRI, literal, or blank node; {@code datatypeIri}
     * and {@code language} refine literals and are mutually exclusive.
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

    /**
     * Referencing object map:
     * {@code [ rr:parentTriplesMap <#TM>; rr:joinCondition [ rr:child "CC"; rr:parent "PC" ] ]}.
     * The objects are the parent map's subjects, joined on the child/parent column
     * pairs representing a foreign key across two tables.
     */
    record RefObject(String parentTriplesMapId, List<JoinCondition> joins) implements ObjectMapSpec {}
}
