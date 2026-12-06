package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;
import java.util.Objects;


/** The exactly-one value source of a term map, shared by the subject, predicate, object and graph positions. */
public sealed interface TermSource
{
    record Template(String value) implements TermSource
    {
        public Template
        {
            Objects.requireNonNull(value, "template value");
        }
    }


    record Column(String name) implements TermSource
    {
        public Column
        {
            Objects.requireNonNull(name, "column name");
        }
    }


    record ConstantIri(String iri) implements TermSource
    {
        public ConstantIri
        {
            Objects.requireNonNull(iri, "constant IRI");
        }
    }


    /** Datatype and language are the annotations carried by the RDF literal itself. */
    record ConstantLiteral(String lexicalForm, String datatypeIri, String language) implements TermSource
    {
        public ConstantLiteral
        {
            Objects.requireNonNull(lexicalForm, "constant literal lexical form");

            if(datatypeIri != null && language != null)
                throw new IllegalArgumentException("a constant literal cannot have both datatype and language");
        }
    }


    /**
     * Checks the maps of a position that holds IRIs only (predicate and graph maps): each is a constant IRI, a
     * template or a column.
     *
     * @return an unmodifiable copy of the maps
     */
    static List<TermSource> requireIriMaps(List<TermSource> maps, String name)
    {
        for(TermSource map : maps)
            if(map instanceof ConstantLiteral)
                throw new IllegalArgumentException("a " + name + " cannot use a literal constant");

        return List.copyOf(maps);
    }
}
