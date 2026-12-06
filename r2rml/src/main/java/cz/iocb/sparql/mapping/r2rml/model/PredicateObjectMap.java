package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * A predicate-object map.
 *
 * @param predicateMaps the predicate maps given by {@code rr:predicate} or {@code rr:predicateMap}, at least one
 * @param objects the object maps given by {@code rr:objectMap} or {@code rr:object}, at least one
 * @param graphMaps the graph maps given by {@code rr:graph} or {@code rr:graphMap}; the triples go to these graphs and
 *            to those of the subject map (R2RML section 9)
 */
public record PredicateObjectMap(List<TermSource> predicateMaps, List<ObjectMapSpec> objects,
        List<TermSource> graphMaps)
{
    public PredicateObjectMap
    {
        predicateMaps = List.copyOf(predicateMaps);
        objects = List.copyOf(objects);
        graphMaps = List.copyOf(graphMaps);
    }
}
