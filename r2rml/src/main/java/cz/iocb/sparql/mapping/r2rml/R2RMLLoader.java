package cz.iocb.sparql.mapping.r2rml;

import java.io.InputStream;
import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.apache.jena.irix.IRIException;
import org.apache.jena.irix.IRIx;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.DatabaseSchema;
import cz.iocb.sparql.mapping.r2rml.ColumnTypeResolver.R2RMLSchemaRuntimeException;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;



/**
 * Loads an R2RML mapping document and produces a {@link SparqlDatabaseConfiguration}
 * usable by the IDSM SPARQL engine.
 *
 * <p>Scope and behaviour are defined in {@code /PHASE1.md} and
 * {@code /plans/let-splan-implementatio-of-typed-naur.md} (Plan A).
 */
public class R2RMLLoader
{
    public static final String DEFAULT_BASE_IRI = "http://iocb.cz/r2rml/";


    /**
     * Translate an R2RML mapping into an engine configuration.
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
     * Translate an R2RML mapping with the processor base used for relative IRIs
     * in both the mapping graph and generated terms.
     */
    public SparqlDatabaseConfiguration load(String service, DataSource datasource, InputStream r2rmlTurtle,
            String baseIri) throws SQLException, R2RMLParseException
    {
        validateBaseIri(baseIri);

        List<TriplesMap> tms = new R2RMLParser().parse(r2rmlTurtle, baseIri);

        DatabaseSchema schema = new DatabaseSchema(datasource);
        SparqlDatabaseConfiguration config = new SparqlDatabaseConfiguration(service, datasource, schema, false);

        ColumnTypeResolver columnTypes = new ColumnTypeResolver(datasource);
        IriClassPicker iriPicker = new IriClassPicker(columnTypes, baseIri);
        LiteralClassPicker literalPicker = new LiteralClassPicker(columnTypes);
        R2RMLTranslator translator = new R2RMLTranslator(iriPicker, literalPicker, columnTypes);

        try
        {
            translator.translate(tms, config);
        }
        catch(R2RMLSchemaRuntimeException e)
        {
            throw new R2RMLSchemaException(e.getMessage(), e.getCause());
        }

        return config;
    }


    private static void validateBaseIri(String baseIri) throws R2RMLSyntaxException
    {
        try
        {
            IRIx iri = IRIx.create(baseIri);
            if(!iri.isAbsolute() || iri.hasViolations())
                throw new R2RMLSyntaxException("processor base IRI must be a valid absolute IRI: '" + baseIri + "'");
        }
        catch(IRIException | NullPointerException e)
        {
            throw new R2RMLSyntaxException("processor base IRI must be a valid absolute IRI: '" + baseIri + "'", e);
        }
    }
}
