package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * Parsed representation of an R2RML TriplesMap.
 *
 * @param id                   subject IRI of the TriplesMap node (used as an
 *                             internal identifier for {@code rr:parentTriplesMap}
 *                             references)
 * @param logicalTable         the source relation ({@code rr:logicalTable}):
 *                             a base table name or a SQL-query-backed view
 * @param subject              parsed subject map
 * @param predicateObjectMaps  zero or more predicate-object maps
 */
public record TriplesMap(String id, LogicalTable logicalTable, SubjectMap subject,
        List<PredicateObjectMap> predicateObjectMaps)
{
}
