package cz.iocb.sparql.mapping.r2rml;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.apache.jena.rdf.model.AnonId;
import org.apache.jena.rdf.model.Literal;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.Statement;
import org.apache.jena.rdf.model.StmtIterator;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.riot.RiotException;
import org.apache.jena.riot.lang.LabelToNode;
import cz.iocb.sparql.mapping.r2rml.model.JoinCondition;
import cz.iocb.sparql.mapping.r2rml.model.LogicalTable;
import cz.iocb.sparql.mapping.r2rml.model.ObjectMapSpec;
import cz.iocb.sparql.mapping.r2rml.model.PredicateObjectMap;
import cz.iocb.sparql.mapping.r2rml.model.SubjectMap;
import cz.iocb.sparql.mapping.r2rml.model.TermSource;
import cz.iocb.sparql.mapping.r2rml.model.TermType;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;


/**
 * Parses an R2RML mapping into {@link TriplesMap} records and checks that it is valid R2RML. Inverse expressions are
 * checked for the whole document first, as they can be on term maps that no triples map uses.
 */
final class R2RMLParser
{
    private record LiteralAnnotations(String datatypeIri, String language)
    {
    }


    /**
     * Parses Turtle using {@code documentBaseIri} for relative IRIs. The document is read before Jena parses it: Jena
     * would report a failure to read as a syntax error or an unchecked exception, and replace bytes that are not UTF-8.
     */
    List<TriplesMap> parse(InputStream r2rmlTurtle, String documentBaseIri) throws IOException, R2RMLParseException
    {
        byte[] document = r2rmlTurtle.readAllBytes();

        try
        {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(document));
        }
        catch(CharacterCodingException e)
        {
            throw new R2RMLSyntaxException("invalid R2RML Turtle: the document is not valid UTF-8", e);
        }

        Model model = ModelFactory.createDefaultModel();

        try
        {
            // blank nodes labelled in document order, so that a document always yields the same configuration
            RDFParser.source(new ByteArrayInputStream(document)).lang(Lang.TURTLE).base(documentBaseIri)
                    .labelToNode(LabelToNode.createIncremental()).parse(model);
        }
        catch(RiotException e)
        {
            throw new R2RMLSyntaxException("invalid R2RML Turtle: " + e.getMessage(), e);
        }

        return parse(model);
    }


    List<TriplesMap> parse(Model model) throws R2RMLParseException
    {
        scanInverseExpressions(model);

        return collectTriplesMaps(model);
    }


    /** Checks the {@code rr:inverseExpression}s, which are then ignored. */
    private void scanInverseExpressions(Model model) throws R2RMLSyntaxException
    {
        for(Statement statement : statements(model, R2RMLVocab.inverseExpression))
        {
            Resource owner = statement.getSubject();

            if(!statement.getObject().isLiteral())
                throw new R2RMLSyntaxException(
                        "rr:inverseExpression must be a literal (subject: " + owner + ")");

            if(statement.getObject().asLiteral().getLexicalForm().isBlank())
                throw new R2RMLSyntaxException(
                        "rr:inverseExpression must not be empty (subject: " + owner + ")");

            // allowed on column- and template-valued term maps only (R2RML 7.7)
            if(!owner.hasProperty(R2RMLVocab.column) && !owner.hasProperty(R2RMLVocab.template))
                throw new R2RMLSyntaxException("rr:inverseExpression requires a column-valued or "
                        + "template-valued term map (subject: " + owner + ")");

            // only checks that it is single-valued
            singleStatement(owner, R2RMLVocab.inverseExpression);
        }
    }


    /**
     * Finds triples maps from all defining properties, including malformed maps without a logical table, ordered by
     * their identifiers: the order decides the names the configuration gives to views, classes and the virtual tables
     * of quads.
     */
    private List<TriplesMap> collectTriplesMaps(Model model) throws R2RMLParseException
    {
        Map<String, Resource> tmSubjects = new TreeMap<>();

        for(Property defining : List.of(R2RMLVocab.logicalTable, R2RMLVocab.subjectMap, R2RMLVocab.subject,
                R2RMLVocab.predicateObjectMap))
            for(Statement statement : statements(model, defining))
                tmSubjects.put(tmId(statement.getSubject()), statement.getSubject());

        List<TriplesMap> tms = new ArrayList<>();
        for(Resource tm : tmSubjects.values())
            tms.add(parseTriplesMap(tm));
        return tms;
    }


    private TriplesMap parseTriplesMap(Resource tm) throws R2RMLParseException
    {
        Statement logicalTable = singleStatement(tm, R2RMLVocab.logicalTable);
        if(logicalTable == null)
            throw new R2RMLSyntaxException("triples map is missing rr:logicalTable (subject: " + tm + ")");

        LogicalTable table = parseLogicalTable(resourceOf(logicalTable.getObject(), "rr:logicalTable", tm));

        SubjectMap subjectMap = parseSubjectMap(tm);

        List<PredicateObjectMap> poms = new ArrayList<>();
        for(RDFNode value : values(tm, R2RMLVocab.predicateObjectMap))
            poms.add(parsePredicateObjectMap(resourceOf(value, "rr:predicateObjectMap", tm)));

        return new TriplesMap(tmId(tm), table, subjectMap, poms);
    }


    /** Parses a logical table, which has exactly one of {@code rr:tableName} and {@code rr:sqlQuery}. */
    private LogicalTable parseLogicalTable(Resource lt) throws R2RMLSyntaxException
    {
        boolean hasTableName = lt.hasProperty(R2RMLVocab.tableName);
        boolean hasSqlQuery = lt.hasProperty(R2RMLVocab.sqlQuery);

        if(!hasTableName && !hasSqlQuery)
            throw new R2RMLSyntaxException("rr:logicalTable is missing rr:tableName or rr:sqlQuery (subject: " + lt
                    + ")");

        if(hasTableName && hasSqlQuery)
            throw new R2RMLSyntaxException("rr:logicalTable must not specify both rr:tableName and rr:sqlQuery "
                    + "(subject: " + lt + ")");

        if(hasTableName)
        {
            // rr:sqlVersion belongs to R2RML views only
            if(lt.hasProperty(R2RMLVocab.sqlVersion))
                throw new R2RMLSyntaxException(
                        "rr:sqlVersion requires rr:sqlQuery (subject: " + lt + ")");

            return new LogicalTable.BaseTableName(nonBlankString(lt, R2RMLVocab.tableName, "rr:tableName"));
        }

        String query = nonBlankString(lt, R2RMLVocab.sqlQuery, "rr:sqlQuery");

        List<String> sqlVersions = new ArrayList<>();
        for(RDFNode version : values(lt, R2RMLVocab.sqlVersion))
        {
            if(!version.isURIResource())
                throw new R2RMLSyntaxException("rr:sqlVersion must be an IRI (subject: " + lt + ")");
            if(!R2RMLVocab.SQL_VERSIONS.contains(version.asResource().getURI()))
                throw new R2RMLSyntaxException("undefined SQL version identifier <" + version.asResource().getURI()
                        + "> (subject: " + lt + ")");
            sqlVersions.add(version.asResource().getURI());
        }

        return new LogicalTable.SqlQuery(query, sqlVersions);
    }


    private SubjectMap parseSubjectMap(Resource tm) throws R2RMLParseException
    {
        Resource sm = resolveMap(tm, R2RMLVocab.subjectMap, R2RMLVocab.subject, "rr:subjectMap");
        if(sm == null)
            throw new R2RMLSyntaxException("rr:subjectMap / rr:subject missing on " + tm);

        TermSource source = parseIriTermSource(sm, "rr:subjectMap");

        // rr:termType does not apply to constant-valued term maps (R2RML 7.4)
        TermType termType = source instanceof TermSource.ConstantIri
                ? TermType.IRI : parseTermType(sm, TermType.IRI);

        if(termType != TermType.IRI && termType != TermType.BLANK_NODE)
            throw new R2RMLSyntaxException(
                    "rr:subjectMap rr:termType must be rr:IRI or rr:BlankNode (subject: " + sm + ")");

        List<String> classes = new ArrayList<>();
        for(RDFNode value : values(sm, R2RMLVocab.rrClass))
        {
            if(!value.isURIResource())
                throw new R2RMLSyntaxException("rr:class must be an IRI (subject: " + sm + ")");
            classes.add(validIri(value, "rr:class", sm));
        }

        return new SubjectMap(termType, source, classes, parseGraphs(sm));
    }


    /**
     * Reads the value source of a term map that may generate IRIs: exactly one of {@code rr:template},
     * {@code rr:column} and an IRI-valued {@code rr:constant}.
     */
    private static TermSource parseIriTermSource(Resource map, String name) throws R2RMLParseException
    {
        rejectLiteralAnnotations(map, name);
        return parseTermSource(map, name, false);
    }


    private static void rejectLiteralAnnotations(Resource map, String name) throws R2RMLSyntaxException
    {
        for(Property property : List.of(R2RMLVocab.datatype, R2RMLVocab.language))
            if(map.hasProperty(property))
                throw new R2RMLSyntaxException("rr:" + property.getLocalName() + " is not allowed on " + name
                        + " (subject: " + map + ")");
    }


    /**
     * Reads a predicate or graph map, which generates IRIs only (R2RML sections 6.3 and 9): a template or column
     * map may state rr:termType rr:IRI, nothing else.
     */
    private static TermSource parseIriTermMap(Resource map, String name) throws R2RMLParseException
    {
        TermSource source = parseIriTermSource(map, name);

        if(!(source instanceof TermSource.ConstantIri) && parseTermType(map, TermType.IRI) != TermType.IRI)
            throw new R2RMLSyntaxException(name + " rr:termType must be rr:IRI (subject: " + map + ")");

        return source;
    }


    private PredicateObjectMap parsePredicateObjectMap(Resource pom) throws R2RMLParseException
    {
        List<TermSource> predicates = parsePredicates(pom);
        List<ObjectMapSpec> objects = parseObjectMaps(pom);
        List<TermSource> graphs = parseGraphs(pom);

        return new PredicateObjectMap(predicates, objects, graphs);
    }


    /**
     * Collects every predicate map on {@code pom}: the shortcut {@code rr:predicate <IRI>} and the verbose
     * {@code rr:predicateMap}, a general term map generating IRIs from {@code rr:constant}, {@code rr:column} or
     * {@code rr:template}.
     */
    private List<TermSource> parsePredicates(Resource pom) throws R2RMLParseException
    {
        List<TermSource> predicates = new ArrayList<>();

        for(RDFNode predicate : values(pom, R2RMLVocab.predicate))
        {
            if(!predicate.isURIResource())
                throw new R2RMLSyntaxException("rr:predicate must be an IRI (subject: " + pom + ")");
            predicates.add(new TermSource.ConstantIri(validIri(predicate, "rr:predicate", pom)));
        }

        for(RDFNode predicateMap : values(pom, R2RMLVocab.predicateMap))
            predicates.add(parseIriTermMap(resourceOf(predicateMap, "rr:predicateMap", pom), "rr:predicateMap"));

        if(predicates.isEmpty())
            throw new R2RMLSyntaxException(
                    "rr:predicateObjectMap requires rr:predicate or rr:predicateMap (subject: " + pom + ")");

        return predicates;
    }


    /**
     * Parses the object maps of a predicate-object map, given by {@code rr:objectMap} or {@code rr:object}. R2RML
     * gives graph maps to subject maps and predicate-object maps only, so a graph map on an object map is invalid.
     */
    private List<ObjectMapSpec> parseObjectMaps(Resource pom) throws R2RMLParseException
    {
        List<Resource> omResources = resolveMaps(pom, R2RMLVocab.objectMap, R2RMLVocab.object, "rr:objectMap");
        if(omResources.isEmpty())
            throw new R2RMLSyntaxException(
                    "rr:predicateObjectMap missing rr:objectMap / rr:object (subject: " + pom + ")");

        List<ObjectMapSpec> objects = new ArrayList<>(omResources.size());
        for(Resource om : omResources)
        {
            if((om.hasProperty(R2RMLVocab.graph) || om.hasProperty(R2RMLVocab.graphMap))
                    && !om.getModel().contains(null, R2RMLVocab.subjectMap, om))
                throw new R2RMLSyntaxException("rr:graph / rr:graphMap is not allowed on an object map; R2RML "
                        + "associates graph maps with subject maps and predicate-object maps only (subject: " + om
                        + ")");
            objects.add(parseObjectMap(om));
        }

        return objects;
    }


    private ObjectMapSpec parseObjectMap(Resource om) throws R2RMLParseException
    {
        return om.hasProperty(R2RMLVocab.parentTriplesMap) ? parseRefObjectMap(om) : parseTermObjectMap(om);
    }


    private ObjectMapSpec.RefObject parseRefObjectMap(Resource om) throws R2RMLParseException
    {
        if(om.hasProperty(R2RMLVocab.template) || om.hasProperty(R2RMLVocab.column)
                || om.hasProperty(R2RMLVocab.constant))
            throw new R2RMLSyntaxException("rr:parentTriplesMap cannot combine with rr:template / "
                    + "rr:column / rr:constant (subject: " + om + ")");

        rejectLiteralAnnotations(om, "a referencing object map");
        Resource parent = requiredResource(om, R2RMLVocab.parentTriplesMap, "rr:parentTriplesMap");
        List<JoinCondition> joins = new ArrayList<>();

        for(RDFNode value : values(om, R2RMLVocab.joinCondition))
        {
            Resource join = resourceOf(value, "rr:joinCondition", om);
            String childColumn = requiredString(join, R2RMLVocab.child, "rr:child");
            String parentColumn = requiredString(join, R2RMLVocab.parent, "rr:parent");
            joins.add(new JoinCondition(childColumn, parentColumn));
        }

        return new ObjectMapSpec.RefObject(tmId(parent), joins);
    }


    private ObjectMapSpec.TermObject parseTermObjectMap(Resource om) throws R2RMLParseException
    {
        TermSource source = parseTermSource(om, "rr:objectMap", true);
        TermType termType = resolveObjectTermType(om, source);
        LiteralAnnotations annotations = parseLiteralAnnotations(om);

        validateLiteralAnnotations(om, termType, annotations);
        if(source instanceof TermSource.ConstantLiteral constant)
        {
            rejectLiteralAnnotations(om, "rr:constant");
            annotations = new LiteralAnnotations(constant.datatypeIri(), constant.language());
        }

        return new ObjectMapSpec.TermObject(termType, source, annotations.datatypeIri(), annotations.language());
    }


    private static TermSource parseTermSource(Resource om, String name, boolean allowLiteral)
            throws R2RMLParseException
    {
        String template = optionalString(om, R2RMLVocab.template);
        String column = optionalString(om, R2RMLVocab.column);
        RDFNode constant = optionalNode(om, R2RMLVocab.constant);
        if(constant != null && !allowLiteral && !constant.isURIResource())
            throw new R2RMLSyntaxException(name + " rr:constant must be an IRI (subject: " + om + ")");

        int sourceCount = (template != null ? 1 : 0) + (column != null ? 1 : 0)
                + (constant != null ? 1 : 0);
        if(sourceCount != 1)
            throw new R2RMLSyntaxException(name + " must specify exactly one of rr:template, rr:column, "
                    + "rr:constant (subject: " + om + ")");

        if(template != null)
            return new TermSource.Template(template);
        if(column != null)
            return new TermSource.Column(column);
        return parseConstantSource(om, constant);
    }


    private static TermSource parseConstantSource(Resource om, RDFNode constant) throws R2RMLParseException
    {
        if(constant.isURIResource())
            return new TermSource.ConstantIri(validIri(constant, "rr:constant", om));

        if(!constant.isLiteral())
            throw new R2RMLSyntaxException("rr:constant must be an IRI or literal (subject: " + om + ")");

        Literal literal = constant.asLiteral();
        String language = literal.getLanguage();
        language = language == null || language.isEmpty() ? null : language;

        // as rr:language is checked
        if(language != null && !LanguageTags.valid(language))
            throw new R2RMLSyntaxException(
                    "rr:constant has the invalid language tag \"" + language + "\" (subject: " + om + ")");

        // the model has no place for a direction, and without it the literal would be another term
        String direction = literal.getBaseDirection();
        if(direction != null && !direction.isEmpty())
            throw new R2RMLUnsupportedException("rr:constant with the base direction \"" + direction
                    + "\" is not supported (subject: " + om + ")");

        String datatypeIri = literal.getDatatypeURI();
        // Jena types plain literals as xsd:string
        if(R2RMLVocab.XSD_STRING.equals(datatypeIri) || language != null)
            datatypeIri = null;
        if(datatypeIri != null)
            validIri(datatypeIri, "the datatype of rr:constant", om);

        // Jena accepts "x"^^rdf:langString, which is no RDF literal without a language tag
        if(R2RMLVocab.RDF_LANG_STRING.equals(datatypeIri) || R2RMLVocab.RDF_DIR_LANG_STRING.equals(datatypeIri))
            throw new R2RMLSyntaxException("rr:constant has the datatype <" + datatypeIri
                    + "> but no language tag (subject: " + om + ")");

        return new TermSource.ConstantLiteral(literal.getLexicalForm(), datatypeIri, language);
    }


    private TermType resolveObjectTermType(Resource om, TermSource source) throws R2RMLSyntaxException
    {
        // a constant decides its own term type, rr:termType is ignored
        if(source instanceof TermSource.ConstantIri)
            return TermType.IRI;
        if(source instanceof TermSource.ConstantLiteral)
            return TermType.LITERAL;

        boolean hasLiteralAnnotation = om.hasProperty(R2RMLVocab.datatype)
                || om.hasProperty(R2RMLVocab.language);
        TermType defaultTerm = source instanceof TermSource.Column || hasLiteralAnnotation
                ? TermType.LITERAL : TermType.IRI;
        return parseTermType(om, defaultTerm);
    }


    private LiteralAnnotations parseLiteralAnnotations(Resource om) throws R2RMLSyntaxException
    {
        String datatypeIri = null;
        RDFNode datatype = optionalNode(om, R2RMLVocab.datatype);
        if(datatype != null)
        {
            if(!datatype.isURIResource())
                throw new R2RMLSyntaxException("rr:datatype must be an IRI (subject: " + om + ")");
            datatypeIri = validIri(datatype, "rr:datatype", om);
        }

        String language = optionalString(om, R2RMLVocab.language);
        if(language != null && !LanguageTags.valid(language))
            throw new R2RMLSyntaxException(
                    "rr:language \"" + language + "\" is not a valid language tag (subject: " + om + ")");

        return new LiteralAnnotations(datatypeIri, language);
    }


    private void validateLiteralAnnotations(Resource om, TermType termType, LiteralAnnotations annotations)
            throws R2RMLSyntaxException
    {
        if(annotations.language() != null && annotations.datatypeIri() != null)
            throw new R2RMLSyntaxException("rr:language and rr:datatype are mutually exclusive (subject: " + om + ")");

        if(annotations.language() != null && termType != TermType.LITERAL)
            throw new R2RMLSyntaxException("rr:language requires rr:termType rr:Literal (subject: " + om + ")");

        if(annotations.datatypeIri() != null && termType != TermType.LITERAL)
            throw new R2RMLSyntaxException("rr:datatype requires rr:termType rr:Literal (subject: " + om + ")");
    }


    /**
     * Returns the term map of a map property: the resource of the verbose form ({@code rr:subjectMap},
     * {@code rr:objectMap}, ...), or for the shortcut ({@code rr:subject}, {@code rr:object}, ...) the constant-valued
     * term map it abbreviates (R2RML section 6.2).
     */
    private static Resource resolveMap(Resource owner, Property verbose, Property shortcut, String name)
            throws R2RMLSyntaxException
    {
        Statement v = singleStatement(owner, verbose);
        Statement sc = singleStatement(owner, shortcut);

        if(v != null && sc != null)
            throw new R2RMLSyntaxException(
                    name + " and its shortcut must not both be present (subject: " + owner + ")");

        if(v != null)
        {
            if(!v.getObject().isResource())
                throw new R2RMLSyntaxException(name + " must reference a resource (subject: " + owner + ")");
            return v.getObject().asResource();
        }

        return sc == null ? null : constantTermMap(owner, shortcut, sc.getObject());
    }


    /** Like {@link #resolveMap}, but for a repeatable property (object maps). */
    private static List<Resource> resolveMaps(Resource owner, Property verbose, Property shortcut, String name)
            throws R2RMLSyntaxException
    {
        List<Resource> maps = new ArrayList<>();

        for(RDFNode value : values(owner, verbose))
        {
            if(!value.isResource())
                throw new R2RMLSyntaxException(name + " must reference a resource (subject: " + owner + ")");
            maps.add(value.asResource());
        }

        for(RDFNode value : values(owner, shortcut))
            maps.add(constantTermMap(owner, shortcut, value));

        return maps;
    }


    /**
     * The constant-valued term map of a shortcut, in a model of its own, as the mapping graph is not modified. The
     * document has no node for it, so its label tells an error message where the constant is written.
     */
    private static Resource constantTermMap(Resource owner, Property shortcut, RDFNode constant)
    {
        AnonId label = new AnonId("rr:" + shortcut.getLocalName() + " of " + owner);
        return ModelFactory.createDefaultModel().createResource(label).addProperty(R2RMLVocab.constant, constant);
    }


    private static TermType parseTermType(Resource map, TermType fallback) throws R2RMLSyntaxException
    {
        RDFNode tt = optionalNode(map, R2RMLVocab.termType);
        if(tt == null)
            return fallback;

        if(!tt.isURIResource())
            throw new R2RMLSyntaxException("rr:termType must be an IRI (subject: " + map + ")");

        Resource r = tt.asResource();
        if(r.equals(R2RMLVocab.IRI))
            return TermType.IRI;
        if(r.equals(R2RMLVocab.Literal))
            return TermType.LITERAL;
        if(r.equals(R2RMLVocab.BlankNode))
            return TermType.BLANK_NODE;

        throw new R2RMLSyntaxException("unknown rr:termType <" + r.getURI() + "> (subject: " + map + ")");
    }


    /**
     * Collects every graph map declared on {@code owner}: the shortcut {@code rr:graph <IRI>} and the verbose
     * {@code rr:graphMap}, a general term map generating IRIs. Both are repeatable; {@code rr:defaultGraph} stays the
     * constant it is. An empty result means no graph map was given.
     */
    private static List<TermSource> parseGraphs(Resource owner) throws R2RMLParseException
    {
        List<TermSource> graphs = new ArrayList<>();

        for(RDFNode graph : values(owner, R2RMLVocab.graph))
        {
            if(!graph.isURIResource())
                throw new R2RMLSyntaxException("rr:graph must be an IRI (subject: " + owner + ")");
            graphs.add(new TermSource.ConstantIri(validIri(graph, "rr:graph", owner)));
        }

        for(RDFNode value : values(owner, R2RMLVocab.graphMap))
            graphs.add(parseIriTermMap(resourceOf(value, "rr:graphMap", owner), "rr:graphMap"));

        return graphs;
    }


    private static Resource requiredResource(Resource r, Property p, String name) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        if(s == null || !s.getObject().isResource())
            throw new R2RMLSyntaxException(name + " missing or not a resource (subject: " + r + ")");
        return s.getObject().asResource();
    }


    private static String requiredString(Resource r, Property p, String name) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        if(s == null || !s.getObject().isLiteral())
            throw new R2RMLSyntaxException(name + " missing or not a literal (subject: " + r + ")");
        return s.getString();
    }


    private static String nonBlankString(Resource r, Property p, String name) throws R2RMLSyntaxException
    {
        String value = requiredString(r, p, name);
        if(value.isBlank())
            throw new R2RMLSyntaxException(name + " must not be empty (subject: " + r + ")");
        return value;
    }


    private static String optionalString(Resource r, Property p) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        if(s == null)
            return null;
        if(!s.getObject().isLiteral())
            throw new R2RMLSyntaxException("rr:" + p.getLocalName() + " must be a literal (subject: " + r + ")");
        return s.getString();
    }


    private static RDFNode optionalNode(Resource r, Property p) throws R2RMLSyntaxException
    {
        Statement s = singleStatement(r, p);
        return s == null ? null : s.getObject();
    }


    /**
     * The statement of a property that R2RML allows once, or null if there is none. A repeated one, such as two
     * {@code rr:template}s, is invalid R2RML, where Jena's {@link Resource#getProperty} would pick one of them.
     */
    private static Statement singleStatement(Resource r, Property p) throws R2RMLSyntaxException
    {
        StmtIterator it = r.listProperties(p);
        try
        {
            if(!it.hasNext())
                return null;

            Statement first = it.next();
            if(it.hasNext())
                throw new R2RMLSyntaxException("rr:" + p.getLocalName() + " must not be repeated (subject: " + r + ")");
            return first;
        }
        finally
        {
            it.close();
        }
    }


    /** The statements of the property, as a list, so that Jena's iterator is closed at once. */
    private static List<Statement> statements(Model model, Property property)
    {
        List<Statement> statements = new ArrayList<>();
        StmtIterator iterator = model.listStatements(null, property, (RDFNode) null);
        try
        {
            while(iterator.hasNext())
                statements.add(iterator.next());
        }
        finally
        {
            iterator.close();
        }
        return statements;
    }


    /** The values of the property, as a list, so that Jena's iterator is closed at once. */
    private static List<RDFNode> values(Resource resource, Property property)
    {
        List<RDFNode> values = new ArrayList<>();
        StmtIterator iterator = resource.listProperties(property);
        try
        {
            while(iterator.hasNext())
                values.add(iterator.next().getObject());
        }
        finally
        {
            iterator.close();
        }
        return values;
    }


    /** The node as a resource, or an {@link R2RMLSyntaxException} where Jena would throw an unchecked exception. */
    private static Resource resourceOf(RDFNode node, String name, Resource owner) throws R2RMLSyntaxException
    {
        if(!node.isResource())
            throw new R2RMLSyntaxException(name + " must reference a resource (subject: " + owner + ")");
        return node.asResource();
    }


    /**
     * The IRI of a node that generated triples contain, as a term or as the datatype of a literal. Jena only warns
     * about one that is not valid, such as the {@code <http://example.com/{id}>} of a template written as a constant.
     */
    private static String validIri(RDFNode node, String name, Resource owner) throws R2RMLSyntaxException
    {
        return validIri(node.asResource().getURI(), name, owner);
    }


    private static String validIri(String iri, String name, Resource owner) throws R2RMLSyntaxException
    {
        if(!IriSyntax.isIri(iri))
            throw new R2RMLSyntaxException(name + " is not a valid IRI: <" + iri + "> (subject: " + owner + ")");
        return iri;
    }


    private static String tmId(Resource tm)
    {
        return tm.isAnon() ? "_:" + tm.getId().getLabelString() : tm.getURI();
    }
}
