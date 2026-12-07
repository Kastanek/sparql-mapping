package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/** An object map: a term map ({@link TermObject}) or a referencing object map ({@link RefObject}). */
public sealed interface ObjectMapSpec
{
    /**
     * A term map generating the object. The datatype and the language refine a literal and exclude each other; both
     * are null for other term types.
     */
    record TermObject(TermType termType, TermSource source, String datatypeIri, String language)
            implements ObjectMapSpec
    {
    }


    /** A referencing object map, whose objects are the subjects of the parent triples map joined on {@code joins}. */
    record RefObject(String parentTriplesMapId, List<JoinCondition> joins) implements ObjectMapSpec
    {
        public RefObject
        {
            joins = List.copyOf(joins);
        }
    }
}
