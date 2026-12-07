package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * A triples map.
 *
 * @param id the IRI of the triples map, or {@code _:} and the label of its blank node, by which referencing object
 *            maps name it
 * @param logicalTable the logical table
 * @param subject the subject map
 * @param predicateObjectMaps the predicate-object maps, which may be none
 */
public record TriplesMap(String id, LogicalTable logicalTable, SubjectMap subject,
        List<PredicateObjectMap> predicateObjectMaps)
{
    public TriplesMap
    {
        predicateObjectMaps = List.copyOf(predicateObjectMaps);
    }
}
