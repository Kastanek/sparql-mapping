package cz.iocb.sparql.mapping.r2rml;

import java.io.InputStream;
import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.apache.jena.irix.IRIException;
import org.apache.jena.irix.IRIx;
import org.apache.jena.rdf.model.Model;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.DatabaseSchema;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;



/**
 * Loads an R2RML mapping document and produces a {@link SparqlDatabaseConfiguration}
 * usable by the IDSM SPARQL engine.
 * The document base resolves mapping-document IRIs; the processor base resolves
 * generated IRIs.
 */
public class R2RMLLoader
{
    public static final String DEFAULT_BASE_IRI = "http://iocb.cz/r2rml/";


    /**
     * Translate an R2RML mapping into an engine configuration, using
     * {@link #DEFAULT_BASE_IRI} as both the document and the processor base.
     *
     * @param service     service IRI; may be null
     * @param datasource  live JDBC pool — required for schema introspection
     *                    while picking IRI classes / datatypes
     * @param r2rmlTurtle R2RML mapping document in Turtle syntax
     * @return a configured {@link SparqlDatabaseConfiguration}
     * @throws SQLException        on database errors while building the
     *                             configuration's own schema cache
     * @throws R2RMLParseException on syntactically invalid, unsupported, or
     *                             schema-mismatched R2RML
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle)
            throws SQLException, R2RMLParseException
    {
        return load(service, datasource, r2rmlTurtle, DEFAULT_BASE_IRI);
    }


    /**
     * Translate an R2RML mapping using {@code baseIri} as both the document and
     * the processor base.
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle,
            String baseIri) throws SQLException, R2RMLParseException
    {
        return load(service, datasource, r2rmlTurtle, baseIri, baseIri);
    }


    /**
     * Translate an R2RML mapping with independent document and processor bases.
     *
     * @param documentBaseIri  base for relative IRIs written in the mapping
     *                         document; overridden by a {@code @base} directive
     *                         in the document itself
     * @param processorBaseIri base for relative IRIs generated from database
     *                         values
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle,
            String documentBaseIri, String processorBaseIri) throws SQLException, R2RMLParseException
    {
        validateBaseIri(processorBaseIri, "processor");
        validateBaseIri(documentBaseIri, "document");

        return build(service, datasource, new R2RMLParser().parse(r2rmlTurtle, documentBaseIri), processorBaseIri);
    }


    /**
     * Translate an already parsed mapping graph.
     *
     * @param mapping          the R2RML mapping graph
     * @param processorBaseIri base for relative IRIs generated from database
     *                         values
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
        }
        catch(IllegalArgumentException | IllegalStateException e)
        {
            // the engine refuses a mapping it cannot represent by an unchecked exception
            throw new R2RMLUnsupportedException("the engine refused the mapping: " + e.getMessage(), e);
        }

        return config;
    }


    private static void validateBaseIri(String baseIri, String role) throws R2RMLSyntaxException
    {
        try
        {
            IRIx iri = IRIx.create(baseIri);
            if(!iri.isAbsolute() || iri.hasViolations())
                throw new R2RMLSyntaxException(role + " base IRI must be a valid absolute IRI: '" + baseIri + "'");
        }
        catch(IRIException | NullPointerException e)
        {
            throw new R2RMLSyntaxException(role + " base IRI must be a valid absolute IRI: '" + baseIri + "'", e);
        }
    }
}
