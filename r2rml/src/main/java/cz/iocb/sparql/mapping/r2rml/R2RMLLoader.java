package cz.iocb.sparql.mapping.r2rml;

import java.io.IOException;
import java.io.InputStream;
import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.apache.jena.rdf.model.Model;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.DatabaseSchema;
import cz.iocb.sparql.engine.database.SQLRuntimeException;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;



/**
 * Loads an R2RML mapping into a {@link SparqlDatabaseConfiguration} of the IDSM SPARQL engine. The document base
 * resolves the relative IRIs of the mapping document; the processor base resolves the relative IRIs that the mapping
 * generates.
 *
 * <p>The names of the IRI classes and virtual tables of a configuration are unique within one load only, so the engine
 * refuses to combine most pairs of loaded configurations by {@link SparqlDatabaseConfiguration#addService}. Several
 * mapping documents are served together by merging their graphs, each parsed with its own document base, and loading
 * the merged one.
 */
public class R2RMLLoader
{
    /** The base IRI used when the caller gives none. */
    public static final String DEFAULT_BASE_IRI = "http://iocb.cz/r2rml/";


    /**
     * Loads an R2RML mapping with {@link #DEFAULT_BASE_IRI} as both the document and the processor base.
     *
     * @param service the service IRI, or null
     * @param datasource the database of the mapping, from which the loader reads the types of the mapped columns
     * @param r2rmlTurtle the mapping document in UTF-8 Turtle, which the caller closes
     * @return the configuration
     * @throws IOException if the document cannot be read
     * @throws SQLException if the engine cannot read the schema or validate a registered IRI class
     * @throws R2RMLParseException if the mapping is not valid R2RML, does not fit the database, or cannot be executed
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle)
            throws IOException, SQLException, R2RMLParseException
    {
        return load(service, datasource, r2rmlTurtle, DEFAULT_BASE_IRI);
    }


    /** Loads an R2RML mapping with {@code baseIri} as both the document and the processor base. */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle,
            String baseIri) throws IOException, SQLException, R2RMLParseException
    {
        return load(service, datasource, r2rmlTurtle, baseIri, baseIri);
    }


    /**
     * Loads an R2RML mapping with separate document and processor bases.
     *
     * @param documentBaseIri the base of the relative IRIs written in the mapping document, unless the document sets
     *            its own by {@code @base}
     * @param processorBaseIri the base of the relative IRIs generated from database values
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle,
            String documentBaseIri, String processorBaseIri) throws IOException, SQLException, R2RMLParseException
    {
        validateBaseIri(processorBaseIri, "processor");
        validateBaseIri(documentBaseIri, "document");

        return build(service, datasource, new R2RMLParser().parse(r2rmlTurtle, documentBaseIri), processorBaseIri);
    }


    /**
     * Loads a parsed R2RML mapping graph, which is not modified. Triples maps are ordered by their identifiers, so the
     * order of those that are blank nodes, and with it the names in the configuration and which of several errors is
     * reported, follows the blank-node labels of the graph; a mapping read from Turtle by the other methods gets the
     * same labels on every load. The generated quads do not depend on the order.
     *
     * @param mapping the mapping graph
     * @param processorBaseIri the base of the relative IRIs generated from database values
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, Model mapping,
            String processorBaseIri) throws SQLException, R2RMLParseException
    {
        validateBaseIri(processorBaseIri, "processor");

        return build(service, datasource, new R2RMLParser().parse(mapping), processorBaseIri);
    }


    private static SparqlDatabaseConfiguration build(String service, DataSource datasource, List<TriplesMap> tms,
            String processorBaseIri) throws SQLException, R2RMLParseException
    {
        DatabaseSchema schema = new DatabaseSchema(datasource);
        SparqlDatabaseConfiguration config = new SparqlDatabaseConfiguration(service, datasource, schema, false);

        ColumnTypeResolver columnTypes = new ColumnTypeResolver(datasource, schema);
        IriClassPicker iriPicker = new IriClassPicker(columnTypes, processorBaseIri);
        LiteralClassPicker literalPicker = new LiteralClassPicker(columnTypes);
        R2RMLTranslator translator = new R2RMLTranslator(iriPicker, literalPicker, columnTypes);

        try
        {
            translator.translate(tms, config);
            return config;
        }
        catch(SQLRuntimeException e)
        {
            // Registration checks regular expressions in the database through an unchecked engine API.
            if(e.getCause() instanceof SQLException cause)
                throw cause;
            throw e;
        }
    }


    private static void validateBaseIri(String baseIri, String role) throws R2RMLSyntaxException
    {
        if(!IriClassPicker.isValidAbsoluteIri(baseIri))
            throw new R2RMLSyntaxException(role + " base IRI must be a valid absolute IRI: '" + baseIri + "'");
    }
}
