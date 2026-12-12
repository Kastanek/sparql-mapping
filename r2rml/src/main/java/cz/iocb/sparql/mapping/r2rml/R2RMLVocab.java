package cz.iocb.sparql.mapping.r2rml;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;


/** The terms of the R2RML, RDF and XML Schema vocabularies that the loader uses. */
final class R2RMLVocab
{
    static final String RR = "http://www.w3.org/ns/r2rml#";
    static final String RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
    static final String XSD = "http://www.w3.org/2001/XMLSchema#";

    static final String XSD_STRING = XSD + "string";

    static final String RDF_TYPE = RDF + "type";
    static final String RDF_LANG_STRING = RDF + "langString";
    static final String RDF_DIR_LANG_STRING = RDF + "dirLangString";

    /**
     * The SQL version identifiers of {@code rr:sqlVersion}: {@code rr:SQL2008}, the only one R2RML section 5.2
     * defines, and the identifiers of the list the section refers to
     * (https://www.w3.org/2001/sw/wiki/RDB2RDF/SQL_Version_IRIs). This allowlist does not translate SQL between dialects.
     */
    static final Set<String> SQL_VERSIONS = Stream.of("SQL2008", "Oracle", "MySQL", "MSSQLServer", "HSQLDB",
            "PostgreSQL", "DB2", "Informix", "Ingres", "Progress", "SybaseASE", "SybaseSQLAnywhere", "Virtuoso",
            "Firebird").map(name -> RR + name).collect(Collectors.toUnmodifiableSet());

    static final Property logicalTable = ResourceFactory.createProperty(RR, "logicalTable");
    static final Property tableName = ResourceFactory.createProperty(RR, "tableName");
    static final Property sqlQuery = ResourceFactory.createProperty(RR, "sqlQuery");
    static final Property sqlVersion = ResourceFactory.createProperty(RR, "sqlVersion");

    static final Property subjectMap = ResourceFactory.createProperty(RR, "subjectMap");
    static final Property subject = ResourceFactory.createProperty(RR, "subject");
    static final Property predicateObjectMap = ResourceFactory.createProperty(RR, "predicateObjectMap");
    static final Property predicateMap = ResourceFactory.createProperty(RR, "predicateMap");
    static final Property predicate = ResourceFactory.createProperty(RR, "predicate");
    static final Property objectMap = ResourceFactory.createProperty(RR, "objectMap");
    static final Property object = ResourceFactory.createProperty(RR, "object");

    static final Property template = ResourceFactory.createProperty(RR, "template");
    static final Property column = ResourceFactory.createProperty(RR, "column");
    static final Property constant = ResourceFactory.createProperty(RR, "constant");
    static final Property inverseExpression = ResourceFactory.createProperty(RR, "inverseExpression");
    static final Property termType = ResourceFactory.createProperty(RR, "termType");
    static final Property datatype = ResourceFactory.createProperty(RR, "datatype");
    static final Property language = ResourceFactory.createProperty(RR, "language");
    static final Property rrClass = ResourceFactory.createProperty(RR, "class");
    static final Property graph = ResourceFactory.createProperty(RR, "graph");
    static final Property graphMap = ResourceFactory.createProperty(RR, "graphMap");

    static final Property parentTriplesMap = ResourceFactory.createProperty(RR, "parentTriplesMap");
    static final Property joinCondition = ResourceFactory.createProperty(RR, "joinCondition");
    static final Property child = ResourceFactory.createProperty(RR, "child");
    static final Property parent = ResourceFactory.createProperty(RR, "parent");

    static final Resource IRI = ResourceFactory.createResource(RR + "IRI");
    static final Resource Literal = ResourceFactory.createResource(RR + "Literal");
    static final Resource BlankNode = ResourceFactory.createResource(RR + "BlankNode");
    static final Resource defaultGraph = ResourceFactory.createResource(RR + "defaultGraph");

    private R2RMLVocab()
    {
    }
}
