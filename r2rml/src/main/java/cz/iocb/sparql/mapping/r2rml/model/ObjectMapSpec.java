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
     * Term map in the object position. {@link #source()} makes the R2RML
     * exactly-one-source rule explicit instead of representing it as four
     * nullable fields. {@link TermType} says whether the source generates an IRI,
     * literal, or blank node; {@code datatypeIri} and {@code language} refine
     * literals and are mutually exclusive.
     */
    record TermObject(TermType termType, TermSource source, String datatypeIri, String language)
            implements ObjectMapSpec
    {
        public TermObject
        {
            if(termType == null || source == null)
                throw new IllegalArgumentException("TermObject requires a term type and source");

            if(source instanceof TermSource.ConstantIri && termType != TermType.IRI)
                throw new IllegalArgumentException("an IRI constant requires IRI term type");

            if(source instanceof TermSource.ConstantLiteral && termType != TermType.LITERAL)
                throw new IllegalArgumentException("a literal constant requires Literal term type");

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
