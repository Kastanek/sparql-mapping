package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * A subject map.
 *
 * @param termType {@link TermType#IRI} or {@link TermType#BLANK_NODE}
 * @param source a template, a column or a constant IRI
 * @param classes the IRIs of the {@code rr:class}es
 * @param graphMaps the graph maps given by {@code rr:graph} or {@code rr:graphMap}; none means the default graph
 */
public record SubjectMap(TermType termType, TermSource source, List<String> classes, List<TermSource> graphMaps)
{
    public SubjectMap
    {
        classes = List.copyOf(classes);
        graphMaps = List.copyOf(graphMaps);
    }
}
