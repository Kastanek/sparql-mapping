package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * Parsed representation of an R2RML TriplesMap.
 *
 * @param id                   subject IRI of the TriplesMap node (used as an
 *                             internal identifier for {@code rr:parentTriplesMap}
 *                             references)
 * @param tableName            value of {@code rr:logicalTable / rr:tableName};
 *                             may be schema-qualified as {@code "schema.table"}
 * @param subject              parsed subject map
 * @param predicateObjectMaps  zero or more predicate-object maps
 */
public record TriplesMap(String id, String tableName, SubjectMap subject,
        List<PredicateObjectMap> predicateObjectMaps)
{
}
