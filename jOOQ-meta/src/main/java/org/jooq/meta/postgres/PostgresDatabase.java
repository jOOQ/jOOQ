/*
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *  https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Other licenses:
 * -----------------------------------------------------------------------------
 * Commercial licenses for this work are available. These replace the above
 * Apache-2.0 license and offer limited warranties, support, maintenance, and
 * commercial database integrations.
 *
 * For more information, please visit: https://www.jooq.org/legal/licensing
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 *
 */

package org.jooq.meta.postgres;

import static java.util.Arrays.asList;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static org.jooq.Records.intoList;
import static org.jooq.Records.mapping;
import static org.jooq.Rows.toRowArray;
import static org.jooq.SQLDialect.POSTGRES;
// ...
// ...
// ...
// ...
// ...
import static org.jooq.impl.DSL.array;
import static org.jooq.impl.DSL.case_;
import static org.jooq.impl.DSL.cast;
import static org.jooq.impl.DSL.coalesce;
import static org.jooq.impl.DSL.condition;
import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.currentCatalog;
import static org.jooq.impl.DSL.falseCondition;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.greatest;
import static org.jooq.impl.DSL.inline;
import static org.jooq.impl.DSL.max;
import static org.jooq.impl.DSL.name;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.not;
import static org.jooq.impl.DSL.nullif;
import static org.jooq.impl.DSL.one;
import static org.jooq.impl.DSL.partitionBy;
import static org.jooq.impl.DSL.power;
import static org.jooq.impl.DSL.replace;
import static org.jooq.impl.DSL.row;
import static org.jooq.impl.DSL.rowNumber;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.selectFrom;
import static org.jooq.impl.DSL.sql;
import static org.jooq.impl.DSL.substring;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.unquotedName;
import static org.jooq.impl.DSL.values;
import static org.jooq.impl.DSL.when;
import static org.jooq.impl.SQLDataType.BIGINT;
import static org.jooq.impl.SQLDataType.BOOLEAN;
import static org.jooq.impl.SQLDataType.CLOB;
import static org.jooq.impl.SQLDataType.DECIMAL_INTEGER;
import static org.jooq.impl.SQLDataType.INTEGER;
import static org.jooq.impl.SQLDataType.NUMERIC;
import static org.jooq.impl.SQLDataType.VARCHAR;
import static org.jooq.meta.postgres.information_schema.Tables.ATTRIBUTES;
import static org.jooq.meta.postgres.information_schema.Tables.CHECK_CONSTRAINTS;
import static org.jooq.meta.postgres.information_schema.Tables.COLUMNS;
import static org.jooq.meta.postgres.information_schema.Tables.DOMAINS;
import static org.jooq.meta.postgres.information_schema.Tables.*;
import static org.jooq.meta.postgres.information_schema.Tables.PARAMETERS;
import static org.jooq.meta.postgres.information_schema.Tables.ROUTINES;
import static org.jooq.meta.postgres.information_schema.Tables.SEQUENCES;
import static org.jooq.meta.postgres.information_schema.Tables.TABLES;
import static org.jooq.meta.postgres.information_schema.Tables.TRIGGERS;
import static org.jooq.meta.postgres.information_schema.Tables.VIEWS;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_ATTRIBUTE;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_CLASS;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_CONSTRAINT;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_DEPEND;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_DESCRIPTION;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_ENUM;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_INDEX;
import static org.jooq.meta.postgres.pg_catalog.Tables.*;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_NAMESPACE;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_PROC;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_SEQUENCE;
import static org.jooq.meta.postgres.pg_catalog.Tables.PG_TYPE;
import static org.jooq.tools.jdbc.JDBCUtils.foreignKeyRule;
import static org.jooq.util.postgres.PostgresDSL.arrayAppend;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jooq.CommonTableExpression;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Name;
// ...
import org.jooq.Record;
import org.jooq.Record1;
import org.jooq.Record12;
import org.jooq.Record14;
import org.jooq.Record16;
import org.jooq.Record4;
import org.jooq.Record5;
import org.jooq.Record6;
import org.jooq.Record7;
import org.jooq.Record8;
import org.jooq.Record9;
import org.jooq.Result;
import org.jooq.ResultQuery;
import org.jooq.SQLDialect;
import org.jooq.Select;
import org.jooq.SortOrder;
import org.jooq.Table;
import org.jooq.TableField;
import org.jooq.TableOptions.TableType;
// ...
import org.jooq.conf.ParseUnknownFunctions;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.jooq.impl.ParserException;
import org.jooq.impl.QOM.ForeignKeyRule;
import org.jooq.impl.QOM.GenerationMode;
import org.jooq.impl.QOM.GenerationOption;
import org.jooq.impl.SQLDataType;
import org.jooq.meta.AbstractDatabase;
import org.jooq.meta.AbstractIndexDefinition;
import org.jooq.meta.ArrayDefinition;
import org.jooq.meta.CatalogDefinition;
import org.jooq.meta.ColumnDefinition;
import org.jooq.meta.DataTypeDefinition;
import org.jooq.meta.DefaultCheckConstraintDefinition;
import org.jooq.meta.DefaultDataTypeDefinition;
import org.jooq.meta.DefaultDomainDefinition;
import org.jooq.meta.DefaultEnumDefinition;
import org.jooq.meta.DefaultIndexColumnDefinition;
import org.jooq.meta.DefaultRelations;
import org.jooq.meta.DefaultSequenceDefinition;
import org.jooq.meta.DomainDefinition;
import org.jooq.meta.EnumDefinition;
import org.jooq.meta.IndexColumnDefinition;
import org.jooq.meta.IndexDefinition;
import org.jooq.meta.PackageDefinition;
import org.jooq.meta.ResultQueryDatabase;
import org.jooq.meta.RoutineDefinition;
import org.jooq.meta.SchemaDefinition;
import org.jooq.meta.SequenceDefinition;
import org.jooq.meta.TableDefinition;
import org.jooq.meta.UDTDefinition;
import org.jooq.meta.UniqueKeyDefinition;
import org.jooq.meta.XMLSchemaCollectionDefinition;
import org.jooq.meta.hsqldb.HSQLDBDatabase;
import org.jooq.meta.postgres.information_schema.tables.Attributes;
import org.jooq.meta.postgres.information_schema.tables.CheckConstraints;
import org.jooq.meta.postgres.information_schema.tables.Domains;
import org.jooq.meta.postgres.information_schema.tables.KeyColumnUsage;
import org.jooq.meta.postgres.information_schema.tables.Parameters;
import org.jooq.meta.postgres.information_schema.tables.Routines;
import org.jooq.meta.postgres.information_schema.tables.Triggers;
import org.jooq.meta.postgres.pg_catalog.tables.PgAttribute;
import org.jooq.meta.postgres.pg_catalog.tables.PgClass;
import org.jooq.meta.postgres.pg_catalog.tables.PgConstraint;
import org.jooq.meta.postgres.pg_catalog.tables.PgIndex;
import org.jooq.meta.postgres.pg_catalog.tables.PgInherits;
import org.jooq.meta.postgres.pg_catalog.tables.PgType;
import org.jooq.tools.JooqLogger;

/**
 * Postgres uses the ANSI default INFORMATION_SCHEMA, but unfortunately ships
 * with a non-capitalised version of it: <code>information_schema</code>. Hence
 * the {@link HSQLDBDatabase} is not used here.
 *
 * @author Lukas Eder
 */
public class PostgresDatabase extends AbstractDatabase implements ResultQueryDatabase {

    private static final JooqLogger log = JooqLogger.getLogger(PostgresDatabase.class);

    private Boolean                 is84;
    private Boolean                 is94;
    private Boolean                 is10;
    private Boolean                 is11;
    private Boolean                 is12;
    private Boolean                 is18;
    private Boolean                 canUseRoutines;
    private Boolean                 canCastToEnumType;
    private Boolean                 canCombineArrays;
    private Boolean                 canUseTupleInPredicates;

    @Override
    protected List<IndexDefinition> getIndexes0() throws SQLException {
        List<IndexDefinition> result = new ArrayList<>();

        PgIndex i = PG_INDEX.as("i");
        PgConstraint c = PG_CONSTRAINT.as("c");

        indexLoop:
        for (Record6<String, String, String, Boolean, String[], Integer[]> record : create()
                .select(
                    i.tableClass().pgNamespace().NSPNAME,
                    i.tableClass().RELNAME,
                    i.indexClass().RELNAME,
                    i.INDISUNIQUE,
                    array(
                        select(field("pg_get_indexdef({0}, k + 1, true)", String.class, i.INDEXRELID))
                        .from("generate_subscripts({0}, 1) as k", i.INDKEY)
                        .orderBy(field("k"))
                    ).as("columns"),
                    field("{0}::int[]", Integer[].class, i.INDOPTION).as("asc_or_desc")
                )
                .from(i)
                .where(i.tableClass().pgNamespace().NSPNAME.in(getInputSchemata()))
                .and(getIncludeSystemIndexes()
                    ? noCondition()
                    : row(i.tableClass().pgNamespace().NSPNAME, i.indexClass().RELNAME).notIn(
                        select(c.pgNamespace().NSPNAME, c.CONNAME).from(c)
                      ))
                .orderBy(1, 2, 3)) {

            final SchemaDefinition tableSchema = getSchema(record.get(i.tableClass().pgNamespace().NSPNAME));
            if (tableSchema == null)
                continue indexLoop;

            final String indexName = record.get(i.indexClass().RELNAME);
            final String tableName = record.get(i.tableClass().RELNAME);
            final String[] columns = record.value5();
            final Integer[] options = record.value6();
            final TableDefinition table = getTable(tableSchema, tableName);
            if (table == null)
                continue indexLoop;

            final boolean unique = record.get(i.INDISUNIQUE);

            for (int k = 0; k < columns.length; k++)

                // [#6310] [#6620] Function-based indexes are not yet supported
                // [#11047]        Even without supporting function-based indexes, we might have to parse
                //                 the column expression, because it might be quoted
                // [#16237]        Alternatively, the column could be hidden or excluded
                if (table.getColumn(columns[k]) == null && table.getColumn(columns[k] = tryParseColumnName(columns[k])) == null)
                    continue indexLoop;

                // [#10466] Neither are INCLUDE columns, which are reported as
                //          columns without options
                else if (k >= options.length)
                    continue indexLoop;

            result.add(new AbstractIndexDefinition(tableSchema, indexName, table, unique) {
                List<IndexColumnDefinition> indexColumns = new ArrayList<>();

                {
                    for (int ordinal = 0; ordinal < columns.length; ordinal++) {
                        ColumnDefinition column = table.getColumn(columns[ordinal]);

                        // [#6307] Some background info on this bitwise operation here:
                        // https://stackoverflow.com/a/18128104/521799
                        SortOrder order = (options[ordinal] & 1) == 1 ? SortOrder.DESC : SortOrder.ASC;

                        indexColumns.add(new DefaultIndexColumnDefinition(
                            this,
                            column,
                            order,
                            ordinal + 1
                        ));
                    }
                }

                @Override
                protected List<IndexColumnDefinition> getIndexColumns0() {
                    return indexColumns;
                }
            });
        }

        return result;
    }

    private String tryParseColumnName(String string) {
        try {
            return create()
                .configuration()
                .deriveSettings(s -> s.withParseUnknownFunctions(ParseUnknownFunctions.IGNORE))
                .dsl()
                .parser().parseField(string).getName();
        }
        catch (ParserException e) {
            log.info("Parse error", "Error when parsing column name : " + string, e);
            return string;
        }
    }

    @Override
    protected void loadPrimaryKeys(DefaultRelations relations) throws SQLException {
        for (Record record : primaryKeys(getInputSchemata())) {
            SchemaDefinition schema = getSchema(record.get(KEY_COLUMN_USAGE.TABLE_SCHEMA));
            String key = record.get(KEY_COLUMN_USAGE.CONSTRAINT_NAME);
            String tableName = record.get(KEY_COLUMN_USAGE.TABLE_NAME);
            String columnName = record.get(KEY_COLUMN_USAGE.COLUMN_NAME);

            TableDefinition table = getTable(schema, tableName);
            if (table != null)
                relations.addPrimaryKey(key, table, table.getColumn(columnName));
        }
    }

    @Override
    protected void loadUniqueKeys(DefaultRelations relations) throws SQLException {
        for (Record record : uniqueKeys(getInputSchemata())) {
            SchemaDefinition schema = getSchema(record.get(KEY_COLUMN_USAGE.TABLE_SCHEMA));
            String key = record.get(KEY_COLUMN_USAGE.CONSTRAINT_NAME);
            String tableName = record.get(KEY_COLUMN_USAGE.TABLE_NAME);
            String columnName = record.get(KEY_COLUMN_USAGE.COLUMN_NAME);

            TableDefinition table = getTable(schema, tableName);
            if (table != null)
                relations.addUniqueKey(key, table, table.getColumn(columnName));
        }
    }

    @Override
    public ResultQuery<Record6<String, String, String, String, String, Integer>> primaryKeys(List<String> schemas) {
        return keys(schemas, inline("p"));
    }

    @Override
    public ResultQuery<Record6<String, String, String, String, String, Integer>> uniqueKeys(List<String> schemas) {
        return keys(schemas, inline("u"));
    }

    private ResultQuery<Record6<String, String, String, String, String, Integer>> keys(List<String> schemas, Field<String> constraintType) {
        KeyColumnUsage k = KEY_COLUMN_USAGE.as("k");
        PgConstraint c = PG_CONSTRAINT.as("c");

        return create()
            .select(
                k.TABLE_CATALOG,
                k.TABLE_SCHEMA,
                k.TABLE_NAME,
                k.CONSTRAINT_NAME,
                k.COLUMN_NAME,
                k.ORDINAL_POSITION)
            .from(c)
            .join(k)
                .on(k.TABLE_SCHEMA.eq(c.pgClass().pgNamespace().NSPNAME))
                .and(k.TABLE_NAME.eq(c.pgClass().RELNAME))
                .and(k.CONSTRAINT_SCHEMA.eq(c.pgNamespace().NSPNAME))
                .and(k.CONSTRAINT_NAME.eq(c.CONNAME))
            .where(c.CONTYPE.eq(constraintType))
            .and(c.pgNamespace().NSPNAME.in(schemas))
            .orderBy(
                k.TABLE_SCHEMA.asc(),
                k.TABLE_NAME.asc(),
                k.CONSTRAINT_NAME.asc(),
                k.ORDINAL_POSITION.asc());
    }

    @Override
    protected void loadForeignKeys(DefaultRelations relations) throws SQLException {

        // [#3520] PostgreSQL INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS contains incomplete information about foreign keys
        // The (CONSTRAINT_CATALOG, CONSTRAINT_SCHEMA, CONSTRAINT_NAME) tuple is non-unique, in case two tables share the
        // same CONSTRAINT_NAME.
        // The JDBC driver implements this correctly through the pg_catalog, although the sorting is wrong, too.
        Result<Record> result = create()
            .fetch(getConnection().getMetaData().getExportedKeys(null, null, null));

        // [#17873] The column name casing was fixed in 42.7.5
        boolean upper = result.field("key_seq") == null;
        result
            .sortAsc(upper("key_seq", upper))
            .sortAsc(upper("fk_name", upper))
            .sortAsc(upper("fktable_name", upper))
            .sortAsc(upper("fktable_schem", upper));

        resultLoop:
        for (Record record : result) {
            SchemaDefinition foreignKeySchema = getSchema(record.get(upper("fktable_schem", upper), String.class));
            SchemaDefinition uniqueKeySchema = getSchema(record.get(upper("pktable_schem", upper), String.class));

            if (foreignKeySchema == null || uniqueKeySchema == null)
                continue resultLoop;

            String foreignKey = record.get(upper("fk_name", upper), String.class);
            String foreignKeyTableName = record.get(upper("fktable_name", upper), String.class);
            String foreignKeyColumn = record.get(upper("fkcolumn_name", upper), String.class);
            String uniqueKey = record.get(upper("pk_name", upper), String.class);
            String uniqueKeyTableName = record.get(upper("pktable_name", upper), String.class);
            String uniqueKeyColumn = record.get(upper("pkcolumn_name", upper), String.class);
            ForeignKeyRule deleteRule = foreignKeyRule(record.get(upper("delete_rule", upper), int.class));
            ForeignKeyRule updateRule = foreignKeyRule(record.get(upper("update_rule", upper), int.class));

            TableDefinition foreignKeyTable = getTable(foreignKeySchema, foreignKeyTableName);
            TableDefinition uniqueKeyTable = getTable(uniqueKeySchema, uniqueKeyTableName);

            if (foreignKeyTable != null && uniqueKeyTable != null) {
                relations.addForeignKey(
                    foreignKey,
                    foreignKeyTable,
                    foreignKeyTable.getColumn(foreignKeyColumn),
                    uniqueKey,
                    uniqueKeyTable,
                    uniqueKeyTable.getColumn(uniqueKeyColumn),
                    true,
                    deleteRule,
                    updateRule
                );

                for (IndexDefinition index : getIndexes(uniqueKeyTable)) {
                    if (index.getName().equals(uniqueKey)) {
                        for (UniqueKeyDefinition uk : uniqueKeyTable.getKeys()) {
                            if (uk.getKeyColumns().equals(index.getColumns())) {
                                relations.addForeignKey(
                                    foreignKey,
                                    foreignKeyTable,
                                    foreignKeyTable.getColumn(foreignKeyColumn),
                                    uk.getName(),
                                    uniqueKeyTable,
                                    uniqueKeyTable.getColumn(uniqueKeyColumn),
                                    true
                                );
                            }
                        }
                    }
                }
            }
        }
    }

    private String upper(String string, boolean upper) {
        return upper ? string.toUpperCase() : string;
    }

    @Override
    public ResultQuery<Record5<String, String, String, String, String>> checks(List<String> schemas) {
        CheckConstraints cc = CHECK_CONSTRAINTS.as("cc");

        // [#10940] [#10992] Workaround for issue caused by re-using implicit join paths
        PgConstraint pc = PG_CONSTRAINT.as("pc");

        Field<String> tableCatalog = field(name("table_catalog"), VARCHAR);
        Field<String> tableSchema = field(name("table_schema"), VARCHAR);
        Field<String> tableName = field(name("table_name"), VARCHAR);
        Field<String> constraintName = field(name("constraint_name"), VARCHAR);
        Field<String> constraintText = field(name("constraint_text"), VARCHAR);

        return create()
            .select(
                tableCatalog,
                tableSchema,
                tableName,
                constraintName,
                constraintText)
            .from(
                 select(
                    currentCatalog().as(tableCatalog),
                    pc.pgClass().pgNamespace().NSPNAME.as(tableSchema),
                    pc.pgClass().RELNAME.as(tableName),
                    pc.CONNAME.as(cc.CONSTRAINT_NAME).as(constraintName),
                    replace(field("pg_get_constraintdef({0}.oid)", VARCHAR, pc), inline("CHECK "), inline("")).as(constraintText))
                .from(pc)
                .where(pc.CONTYPE.eq(inline("c")))
                .unionAll(
                    getIncludeSystemCheckConstraints()
                  ? select(
                        currentCatalog(),
                        pc.pgClass().pgNamespace().NSPNAME,
                        pc.pgClass().RELNAME,
                        cc.CONSTRAINT_NAME,
                        cc.CHECK_CLAUSE
                    )
                    .from(pc)
                    .join(cc)
                    .on(pc.CONNAME.eq(cc.CONSTRAINT_NAME))
                    .and(pc.pgNamespace().NSPNAME.eq(cc.CONSTRAINT_NAME))
                    .where(row(pc.pgClass().pgNamespace().NSPNAME, pc.pgClass().RELNAME, cc.CONSTRAINT_NAME).notIn(
                        select(
                            pc.pgClass().pgNamespace().NSPNAME,
                            pc.pgClass().RELNAME,
                            pc.CONNAME)
                        .from(pc)
                        .where(pc.CONTYPE.eq(inline("c")))
                    ))
                  : select(inline(""), inline(""), inline(""), inline(""), inline("")).where(falseCondition()))
                .asTable("t")
            )
            .where(tableSchema.in(schemas))
            .orderBy(1, 2, 3);
    }

    @Override
    protected void loadCheckConstraints(DefaultRelations relations) throws SQLException {
        CheckConstraints cc = CHECK_CONSTRAINTS.as("cc");

        // [#10940] [#10992] Workaround for issue caused by re-using implicit join paths
        PgConstraint pc = PG_CONSTRAINT.as("pc");

        for (Record record : checks(getInputSchemata())) {
            SchemaDefinition schema = getSchema(record.get("table_schema", String.class));
            TableDefinition table = getTable(schema, record.get("table_name", String.class));

            if (table != null) {
                relations.addCheckConstraint(table, new DefaultCheckConstraintDefinition(
                    schema,
                    table,
                    record.get("constraint_name", String.class),
                    record.get("constraint_text", String.class)
                ));
            }
        }
    }

    /**
     * A query that produces table constraint flags for relevant tables for a
     * set of input schemas.
     * <p>
     * The resulting columns are:
     * <ol>
     * <li>Catalog name</li>
     * <li>Schema name</li>
     * <li>Table name</li>
     * <li>Constraint name</li>
     * <li>Enforced</li>
     * <li>Deferrable</li>
     * <li>Initially deferred</li>
     * </ol>
     *
     * @return The query or <code>null</code> if this implementation doesn't
     *         support the query.
     */
    @Override
    public ResultQuery<Record7<String, String, String, String, Boolean, Boolean, Boolean>> constraintFlags(List<String> schemas) {
        return create()
            .select(
                currentCatalog(),
                PG_CONSTRAINT.pgNamespace().NSPNAME,
                PG_CONSTRAINT.pgClass().RELNAME,
                PG_CONSTRAINT.CONNAME,
                is18()
                    ? PG_CONSTRAINT.CONENFORCED
                    : inline(true).as(PG_CONSTRAINT.CONENFORCED),
                PG_CONSTRAINT.CONDEFERRABLE,
                PG_CONSTRAINT.CONDEFERRED)
            .from(PG_CONSTRAINT)
            .where(PG_CONSTRAINT.pgNamespace().NSPNAME.in(schemas))
            .orderBy(
                PG_CONSTRAINT.pgNamespace().NSPNAME,
                PG_CONSTRAINT.pgClass().RELNAME,
                PG_CONSTRAINT.CONNAME);
    }

    @Override
    protected List<TableDefinition> getTables0() throws SQLException {
        List<TableDefinition> result = new ArrayList<>();
        Map<Name, PostgresTableDefinition> map = new HashMap<>();

        Select<Record9<String, String, String, String, String, String, String, String, Integer>> empty =
            select(inline(""), inline(""), inline(""), inline(""), inline(""), inline(""), inline(""), inline(""), inline(null, INTEGER))
            .where(falseCondition());

        for (Record record : create()
                .select()
                .from(
                     select(
                        TABLES.TABLE_SCHEMA,
                        TABLES.TABLE_NAME,
                        TABLES.TABLE_NAME.as("specific_name"),
                        inline(null, CLOB).as("argtypes"),
                        PG_DESCRIPTION.DESCRIPTION,
                        when(TABLES.TABLE_TYPE.eq(inline("VIEW")), inline(TableType.VIEW.name()))
                            .else_(inline(TableType.TABLE.name())).as("table_type"),
                        inline("").as(ROUTINES.TYPE_UDT_SCHEMA),
                        inline("").as(ROUTINES.TYPE_UDT_NAME),
                        inline(null, INTEGER).as("overload"))
                    .from(TABLES)
                    .join(PG_CLASS)
                        .on(PG_CLASS.RELNAME.eq(TABLES.TABLE_NAME))
                        .and(PG_CLASS.pgNamespace().NSPNAME.eq(TABLES.TABLE_SCHEMA))
                    .leftJoin(PG_DESCRIPTION)
                        .on(PG_DESCRIPTION.OBJOID.eq(PG_CLASS.OID))
                        .and(PG_DESCRIPTION.CLASSOID.eq(field("'pg_class'::regclass", BIGINT)))
                        .and(PG_DESCRIPTION.OBJSUBID.eq(inline(0)))
                    .leftJoin(VIEWS)
                        .on(TABLES.TABLE_SCHEMA.eq(VIEWS.TABLE_SCHEMA))
                        .and(TABLES.TABLE_NAME.eq(VIEWS.TABLE_NAME))
                    .where(TABLES.TABLE_SCHEMA.in(getInputSchemata()))

                    // To stay on the safe side, if the INFORMATION_SCHEMA ever
                    // includes materialised views, let's exclude them from here
                    .and(canUseTupleInPredicates()
                        ? row(TABLES.TABLE_SCHEMA, TABLES.TABLE_NAME).notIn(
                            select(
                                PG_CLASS.pgNamespace().NSPNAME,
                                PG_CLASS.RELNAME)
                            .from(PG_CLASS)
                            .where(PG_CLASS.RELKIND.eq(inline("m"))))
                        : noCondition()
                    )

                // [#3254] Materialised views are reported only in PG_CLASS, not
                //         in INFORMATION_SCHEMA.TABLES
                // [#8478] CockroachDB cannot compare "sql_identifier" types (varchar)
                //         from information_schema with "name" types from pg_catalog
                .unionAll(
                    select(
                        field("{0}::varchar", PG_CLASS.pgNamespace().NSPNAME.getDataType(), PG_CLASS.pgNamespace().NSPNAME),
                        field("{0}::varchar", PG_CLASS.RELNAME.getDataType(), PG_CLASS.RELNAME),
                        field("{0}::varchar", PG_CLASS.RELNAME.getDataType(), PG_CLASS.RELNAME),
                        inline(null, CLOB),
                        PG_DESCRIPTION.DESCRIPTION,
                        inline(TableType.MATERIALIZED_VIEW.name()).as("table_type"),
                        inline(""),
                        inline(""),
                        inline(null, INTEGER))
                    .from(PG_CLASS)
                    .leftOuterJoin(PG_DESCRIPTION)
                        .on(PG_DESCRIPTION.OBJOID.eq(PG_CLASS.OID))
                        .and(PG_DESCRIPTION.CLASSOID.eq(field("'pg_class'::regclass", BIGINT)))
                        .and(PG_DESCRIPTION.OBJSUBID.eq(inline(0)))
                    .where(PG_CLASS.pgNamespace().NSPNAME.in(getInputSchemata()))
                    .and(PG_CLASS.RELKIND.eq(inline("m"))))

                // [#3375] [#3376] Include table-valued functions in the set of tables
                .unionAll(
                    tableValuedFunctionsAsTables()

                    ?   select(
                            ROUTINES.ROUTINE_SCHEMA,
                            ROUTINES.ROUTINE_NAME,
                            ROUTINES.SPECIFIC_NAME,
                            field("pg_get_function_arguments({0})", CLOB, PG_PROC.OID),
                            PG_DESCRIPTION.DESCRIPTION,
                            inline(TableType.FUNCTION.name()).as("table_type"),
                            ROUTINES.TYPE_UDT_SCHEMA,
                            ROUTINES.TYPE_UDT_NAME,

                            // [#4055] Calculate overload index if applicable, among other
                            //         table-valued functions only (scalar overloads are
                            //         generated as routines). The signature is more stable
                            //         than SPECIFIC_NAME, which contains the OID.
                            overload(
                                ROUTINES.ROUTINE_SCHEMA,
                                ROUTINES.ROUTINE_NAME,
                                field("pg_get_function_arguments({0})", VARCHAR, PG_PROC.OID)
                            ))
                        .from(ROUTINES)
                        .join(PG_PROC).on(PG_PROC.pgNamespace().NSPNAME.eq(ROUTINES.SPECIFIC_SCHEMA))
                                      .and(PG_PROC.PRONAME.concat("_").concat(PG_PROC.OID).eq(ROUTINES.SPECIFIC_NAME))
                        .leftOuterJoin(PG_DESCRIPTION)
                            .on(PG_DESCRIPTION.OBJOID.eq(PG_PROC.OID))
                            .and(PG_DESCRIPTION.CLASSOID.eq(field("'pg_proc'::regclass", BIGINT)))
                            .and(PG_DESCRIPTION.OBJSUBID.eq(inline(0)))
                        .where(ROUTINES.ROUTINE_SCHEMA.in(getInputSchemata()))
                        .and(PG_PROC.PRORETSET)

                    :   empty)
                .asTable("tables"))
                .orderBy(1, 2, 4)
                .fetch()) {

            SchemaDefinition schema = getSchema(record.get(TABLES.TABLE_SCHEMA));
            String name = record.get(TABLES.TABLE_NAME);
            String comment = record.get(PG_DESCRIPTION.DESCRIPTION, String.class);
            TableType tableType = record.get("table_type", TableType.class);

            switch (tableType) {
                case FUNCTION: {
                    result.add(new PostgresTableValuedFunction(
                        schema, name,
                        record.get(ROUTINES.SPECIFIC_NAME),
                        comment, null,
                        getSchema(record.get(ROUTINES.TYPE_UDT_SCHEMA)),
                        record.get(ROUTINES.TYPE_UDT_NAME),
                        record.get("overload", String.class)
                    ));
                    break;
                }
                case MATERIALIZED_VIEW: {
                    result.add(new PostgresMaterializedViewDefinition(schema, name, comment));
                    break;
                }
                default: {
                    PostgresTableDefinition t = new PostgresTableDefinition(schema, name, comment, tableType, null);
                    result.add(t);
                    map.put(name(schema.getName(), name), t);
                    break;
                }
            }
        }

        PgClass ct = PG_CLASS.as("ct");
        PgInherits i = PG_INHERITS.as("i");
        PgClass pt = PG_CLASS.as("pt");

        // [#2916] If window functions are not supported (prior to PostgreSQL 8.4), then
        // don't execute the following query:
        if (is84()) {
            for (Record5<String, String, String, String, Integer> inheritance : create()
                .select(
                    ct.pgNamespace().NSPNAME,
                    ct.RELNAME,
                    pt.pgNamespace().NSPNAME,
                    pt.RELNAME,
                    max(i.INHSEQNO).over().partitionBy(i.INHRELID).as("m")
                )
                .from(ct)
                .join(i).on(i.INHRELID.eq(ct.OID))
                .join(pt).on(i.INHPARENT.eq(pt.OID))
                .where(ct.pgNamespace().NSPNAME.in(getInputSchemata()))
                .and(pt.pgNamespace().NSPNAME.in(getInputSchemata()))
            ) {

                Name child = name(inheritance.value1(), inheritance.value2());
                Name parent = name(inheritance.value3(), inheritance.value4());

                if (inheritance.value5() > 1) {
                    log.info("Multiple inheritance",
                        "Multiple inheritance is not supported by jOOQ: " +
                        child +
                        " inherits from " +
                        parent);
                }
                else {
                    PostgresTableDefinition childTable = map.get(child);
                    PostgresTableDefinition parentTable = map.get(parent);

                    if (childTable != null && parentTable != null) {
                        childTable.setParentTable(parentTable);
                        parentTable.getChildTables().add(childTable);
                    }
                }
            }
        }

        return result;
    }

    @Override
    protected List<CatalogDefinition> getCatalogs0() throws SQLException {
        List<CatalogDefinition> result = new ArrayList<>();
        result.add(new CatalogDefinition(this, "", ""));
        return result;
    }

    @Override
    protected List<SchemaDefinition> getSchemata0() throws SQLException {

        // [#1409] Shouldn't select from INFORMATION_SCHEMA.SCHEMATA, as that
        // would only return schemata of which CURRENT_USER is the owner
        return
        create().select(PG_NAMESPACE.NSPNAME)
                .from(PG_NAMESPACE)
                .orderBy(PG_NAMESPACE.NSPNAME)
                .collect(mapping(r -> new SchemaDefinition(this, r.value1(), ""), toList()));
    }

    @Override
    public ResultQuery<Record4<String, String, String, String>> sources(List<String> schemas) {

        // [#9483] Some dialects include materialized views in the INFORMATION_SCHEMA.VIEWS view
        PgClass c = PG_CLASS.as("c");
        Field<String> pgGetViewdef = field("pg_get_viewdef({0})", VARCHAR, c.OID);

        return create()
            .select(
                currentCatalog(),
                c.pgNamespace().NSPNAME,
                c.RELNAME,
                when(c.RELKIND.eq(inline("m")), prependCreateMaterializedView(c.RELNAME, pgGetViewdef, '"'))
                .else_(prependCreateView(c.RELNAME, pgGetViewdef, '"')).as("view_definition"))
            .from(c)
            .where(c.RELKIND.in(inline("v"), inline("m")))
            .and(c.pgNamespace().NSPNAME.in(schemas))
            .orderBy(1, 2, 3);
    }

    /**
     * Comments of objects in a catalog table, obtained by joining
     * <code>pg_description</code>.
     * <p>
     * [#20531] This is equivalent to filtering on
     * <code>obj_description(oid, catalogTable) is not null</code>, but doesn't
     * call the function for every row of the catalog table, which is very slow
     * especially on YugabyteDB.
     */
    private static final Select<Record4<String, String, String, String>> comments(
        Table<?> table,
        Field<Long> oid,
        Field<String> schemaName,
        Field<String> objectName,
        String catalogTable
    ) {
        return select(
                schemaName.as("schema_name"),
                objectName.as("table_name"),
                inline(null, VARCHAR).as("column_name"),
                PG_DESCRIPTION.DESCRIPTION.as("remarks"))
            .from(table)
            .join(PG_DESCRIPTION)
                .on(PG_DESCRIPTION.OBJOID.eq(oid))
                .and(PG_DESCRIPTION.CLASSOID.eq(field("'pg_catalog." + catalogTable + "'::regclass", BIGINT)))
                .and(PG_DESCRIPTION.OBJSUBID.eq(inline(0)));
    }

    @Override
    public ResultQuery<Record5<String, String, String, String, String>> comments(List<String> schemas) {
        Table<?> c =
                     comments(PG_CLASS, PG_CLASS.OID, PG_CLASS.pgNamespace().NSPNAME, PG_CLASS.RELNAME, "pg_class")
            .unionAll(comments(PG_NAMESPACE, PG_NAMESPACE.OID, PG_NAMESPACE.NSPNAME, inline(null, VARCHAR), "pg_namespace"))
            .unionAll(comments(PG_PROC, PG_PROC.OID, PG_PROC.pgNamespace().NSPNAME, PG_PROC.PRONAME, "pg_proc"))
            .unionAll(comments(PG_TYPE, PG_TYPE.OID, PG_TYPE.pgNamespace().NSPNAME, PG_TYPE.TYPNAME, "pg_type"))
            .asTable("c");

        return create()
            .select(
                currentCatalog().as("catalog_name"),
                c.field("schema_name", VARCHAR),
                c.field("table_name", VARCHAR),
                c.field("column_name", VARCHAR),
                c.field("remarks", VARCHAR))
            .from(c)
            .where(c.field("schema_name", VARCHAR).in(schemas))
            .orderBy(1, 2, 3, 4);
    }

    /**
     * A query that produces UDT attributes for a set of input schemas.
     * <p>
     * The resulting columns are:
     * <ol>
     * <li>Catalog name</li>
     * <li>Schema name</li>
     * <li>Package name</li>
     * <li>Type name</li>
     * <li>Attribute name</li>
     * <li>Attribute position</li>
     * <li>Data type name</li>
     * <li>Data type precision</li>
     * <li>Data type scale</li>
     * <li>Data type length units</li>
     * <li>Data type nullability</li>
     * <li>Data type default</li>
     * <li>UDT catalog name</li>
     * <li>UDT schema name</li>
     * <li>UDT package name</li>
     * <li>UDT name</li>
     * </ol>
     *
     * @return The query or <code>null</code> if this implementation doesn't support the query.
     */
    @Override
    public ResultQuery<Record16<String, String, String, String, String, Integer, String, Integer, Integer, Boolean, String, String, String, String, String, String>> attributes(List<String> schemas) {
        switch (create().family()) {





            default: {
                Attributes a = ATTRIBUTES.as("a");
                Domains d = DOMAINS.as("d");
                PgAttribute pg_a = PG_ATTRIBUTE.as("pg_a");

                return create()
                    .select(
                        inline(null, VARCHAR).as("catalog_name"),
                        PG_CLASS.pgNamespace().NSPNAME,
                        inline(null, VARCHAR).as("package_name"),
                        PG_CLASS.RELNAME,
                        a.ATTRIBUTE_NAME,
                        a.ORDINAL_POSITION,
                        coalesce(
                            d.DATA_TYPE,
                            when(a.DATA_TYPE.eq(inline("USER-DEFINED")).and(a.ATTRIBUTE_UDT_NAME.eq(inline("geometry"))), inline("geometry"))
                            .else_(arrayDataType(a.DATA_TYPE, a.ATTRIBUTE_UDT_NAME, pg_a.ATTNDIMS))
                        ).as(a.DATA_TYPE),
                        coalesce(d.CHARACTER_MAXIMUM_LENGTH, a.CHARACTER_MAXIMUM_LENGTH, d.NUMERIC_PRECISION, a.NUMERIC_PRECISION).as(a.NUMERIC_PRECISION),
                        coalesce(d.NUMERIC_SCALE, a.NUMERIC_SCALE).as(a.NUMERIC_SCALE),
                        a.IS_NULLABLE.coerce(BOOLEAN).as(a.IS_NULLABLE),
                        a.ATTRIBUTE_DEFAULT,
                        inline(null, VARCHAR).as("data_type_catalog_name"),
                        a.ATTRIBUTE_UDT_SCHEMA,
                        inline(null, VARCHAR).as("data_type_package_name"),
                        coalesce(
                            d.DATA_TYPE,
                            when(a.DATA_TYPE.eq(inline("USER-DEFINED")), a.ATTRIBUTE_UDT_NAME)
                            .else_(arrayDataType(a.DATA_TYPE, a.ATTRIBUTE_UDT_NAME, pg_a.ATTNDIMS))
                        ).as(a.DATA_TYPE),
                        inline(null, VARCHAR).as("string_length_unit"))
                    .from(PG_CLASS)
                    .join(pg_a).on(pg_a.ATTRELID.eq(PG_CLASS.OID))
                    .join(a)
                        .on(a.ATTRIBUTE_NAME.eq(pg_a.ATTNAME))
                        .and(a.UDT_NAME.eq(pg_a.pgClass().RELNAME))
                        .and(a.UDT_SCHEMA.eq(pg_a.pgClass().pgNamespace().NSPNAME))
                    .leftJoin(d)
                        .on(a.ATTRIBUTE_UDT_CATALOG.eq(d.DOMAIN_CATALOG))
                        .and(a.ATTRIBUTE_UDT_SCHEMA.eq(d.DOMAIN_SCHEMA))
                        .and(a.ATTRIBUTE_UDT_NAME.eq(d.DOMAIN_NAME))
                    .where(PG_CLASS.RELKIND.eq(inline("c")))
                    .and(PG_CLASS.pgNamespace().NSPNAME.in(schemas))
                    .orderBy(
                        PG_CLASS.pgNamespace().NSPNAME,
                        PG_CLASS.RELNAME,
                        a.ORDINAL_POSITION);
            }
        }
    }

    @Override
    public ResultQuery<Record12<String, String, String, String, Integer, Integer, Long, Long, BigDecimal, BigDecimal, Boolean, Long>> sequences(List<String> schemas) {
        CommonTableExpression<Record1<String>> s = name("schemas").fields("schema").as(selectFrom(values(schemas.stream().collect(toRowArray(DSL::val)))));

        return create()
            .with(s)
            .select(
                inline(null, VARCHAR).as("catalog"),
                SEQUENCES.SEQUENCE_SCHEMA,
                SEQUENCES.SEQUENCE_NAME,
                SEQUENCES.DATA_TYPE,
                SEQUENCES.NUMERIC_PRECISION,
                SEQUENCES.NUMERIC_SCALE,
                nullif(SEQUENCES.START_VALUE.cast(BIGINT), inline(1L)).as(SEQUENCES.START_VALUE),
                nullif(SEQUENCES.INCREMENT.cast(BIGINT), inline(1L)).as(SEQUENCES.INCREMENT),
                nullif(SEQUENCES.MINIMUM_VALUE.cast(BIGINT), inline(1L)).coerce(NUMERIC).as(SEQUENCES.MINIMUM_VALUE),
                nullif(SEQUENCES.MAXIMUM_VALUE.cast(DECIMAL_INTEGER),
                    power(cast(inline(2L), DECIMAL_INTEGER), cast(SEQUENCES.NUMERIC_PRECISION.minus(inline(1L)), DECIMAL_INTEGER)).minus(inline(1L))).coerce(NUMERIC).as(SEQUENCES.MAXIMUM_VALUE),
                SEQUENCES.CYCLE_OPTION.cast(BOOLEAN).as(SEQUENCES.CYCLE_OPTION),
                inline(null, BIGINT).as("cache"))
            .from(SEQUENCES)
            .where(SEQUENCES.SEQUENCE_SCHEMA.in(selectFrom(s)))
            .and(!getIncludeSystemSequences()
                ? row(SEQUENCES.SEQUENCE_SCHEMA, SEQUENCES.SEQUENCE_NAME).notIn(
                    select(COLUMNS.TABLE_SCHEMA, COLUMNS.TABLE_NAME.concat(inline("_")).concat(COLUMNS.COLUMN_NAME).concat(inline("_seq")))
                    .from(COLUMNS)
                    .where(columnDefaultFromIdentityExpression())
                  )
                : noCondition())
            .unionAll(is10() && getIncludeSystemSequences()
            ?   select(
                    inline(null, VARCHAR),
                    PG_SEQUENCE.pgClass().pgNamespace().NSPNAME,
                    PG_SEQUENCE.pgClass().RELNAME,
                    PG_SEQUENCE.pgType().TYPNAME,

                    // See https://github.com/postgres/postgres/blob/master/src/backend/catalog/information_schema.sql
                    field("information_schema._pg_numeric_precision({0}, {1})", INTEGER, PG_SEQUENCE.pgType().TYPBASETYPE, PG_SEQUENCE.pgType().TYPTYPMOD),
                    inline(0),
                    PG_SEQUENCE.SEQSTART,
                    PG_SEQUENCE.SEQINCREMENT,
                    PG_SEQUENCE.SEQMIN.coerce(NUMERIC),
                    PG_SEQUENCE.SEQMAX.coerce(NUMERIC),
                    PG_SEQUENCE.SEQCYCLE,
                    inline(null, BIGINT).as("cache"))
                .from(PG_SEQUENCE)
                .where(PG_SEQUENCE.pgClass().pgNamespace().NSPNAME.in(selectFrom(s)))
                .and(PG_SEQUENCE.pgClass().OID.in(
                    select(PG_DEPEND.OBJID)
                    .from(PG_DEPEND)
                    .where(PG_DEPEND.DEPTYPE.eq(inline("i")))
                    .and(PG_DEPEND.CLASSID.eq(field("'pg_class'::regclass", PG_DEPEND.CLASSID.getDataType())))
                ))
                // AND NOT EXISTS (SELECT 1 FROM pg_depend WHERE classid = 'pg_class'::regclass AND objid = c.oid AND deptype = 'i')
            :   select(inline(""), inline(""), inline(""), inline(""), inline(0), inline(0), inline(0L), inline(0L), inline(BigDecimal.ZERO), inline(BigDecimal.ZERO), inline(false), inline(0L))
                .where(falseCondition()))
            .orderBy(2, 3);
    }

    protected Condition columnDefaultFromIdentityExpression() {
        return COLUMNS.COLUMN_DEFAULT.eq(
            inline("nextval('").concat(COLUMNS.TABLE_NAME.concat(inline("_")).concat(COLUMNS.COLUMN_NAME)).concat(inline("_seq'::regclass)"))
        )
        .or(COLUMNS.COLUMN_DEFAULT.eq(
            inline("nextval('").concat(COLUMNS.TABLE_SCHEMA.concat(inline(".")).concat(COLUMNS.TABLE_NAME).concat(inline("_")).concat(COLUMNS.COLUMN_NAME)).concat(inline("_seq'::regclass)"))
        ));
    }

    @Override
    protected List<SequenceDefinition> getSequences0() throws SQLException {
        List<SequenceDefinition> result = new ArrayList<>();

        for (Record record : sequences(getInputSchemata())) {
            SchemaDefinition schema = getSchema(record.get(SEQUENCES.SEQUENCE_SCHEMA));

            DataTypeDefinition type = new DefaultDataTypeDefinition(
                this, schema,
                record.get(SEQUENCES.DATA_TYPE),
                0,
                record.get(SEQUENCES.NUMERIC_PRECISION),
                record.get(SEQUENCES.NUMERIC_SCALE),
                false,
                (String) null
            );

            result.add(new DefaultSequenceDefinition(
                schema,
                record.get(SEQUENCES.SEQUENCE_NAME),
                type,
                null,
                record.get(SEQUENCES.START_VALUE, BigInteger.class),
                record.get(SEQUENCES.INCREMENT, BigInteger.class),
                record.get(SEQUENCES.MINIMUM_VALUE, BigInteger.class),
                record.get(SEQUENCES.MAXIMUM_VALUE, BigInteger.class),
                record.get(SEQUENCES.CYCLE_OPTION, Boolean.class),
                null // [#9442] The CACHE flag is not available from SEQUENCES
            ));
        }

        return result;
    }

    @Override
    public ResultQuery<Record6<String, String, String, String, String, Integer>> enums(List<String> schemas) {
        switch (create().family()) {





            default: {

                // [#9509] This query is used by org.jooq.Meta (via MetaSQL), not
                //         by getEnums0(), which also supports older versions of
                //         PostgreSQL without pg_enum.enumsortorder (PG 9.1+).
                //         Enum types without literals produce a single row with
                //         a NULL literal.
                return create()
                    .select(
                        inline(null, VARCHAR).as("catalog"),
                        PG_TYPE.pgNamespace().NSPNAME,
                        inline(null, VARCHAR).as("column_name"),
                        PG_TYPE.TYPNAME,
                        PG_ENUM.ENUMLABEL,
                        rowNumber().over(partitionBy(PG_TYPE.OID).orderBy(PG_ENUM.ENUMSORTORDER)).as("position"))
                    .from(PG_TYPE)
                    .leftJoin(PG_ENUM)
                        .on(PG_ENUM.ENUMTYPID.eq(PG_TYPE.OID))
                    .where(PG_TYPE.TYPTYPE.eq(inline("e")))
                    .and(PG_TYPE.pgNamespace().NSPNAME.in(schemas))
                    .orderBy(2, 4, 6);
            }
        }
    }

    static record Identifier(String schema, String name, String comment) {}

    @Override
    protected List<EnumDefinition> getEnums0() throws SQLException {
        List<EnumDefinition> result = new ArrayList<>();

        // [#2736] This table is unavailable in Amazon Redshift
        if (exists(PG_ENUM)) {

            // [#2707] Fetch all enum type names first, in order to be able to
            // perform enumlabel::[typname] casts in the subsequent query for
            // cross-version compatible enum literal ordering
            for (Identifier type : create()
                    .select(
                        PG_TYPE.pgNamespace().NSPNAME,
                        PG_TYPE.TYPNAME,
                        PG_DESCRIPTION.DESCRIPTION)
                    .from(PG_TYPE)
                        .leftJoin(PG_DESCRIPTION)
                        .on(PG_TYPE.OID.eq(PG_DESCRIPTION.OBJOID))
                        .and(PG_DESCRIPTION.CLASSOID.eq(field("'pg_type'::regclass", BIGINT)))
                        .and(PG_DESCRIPTION.OBJSUBID.eq(0))
                    .where(PG_TYPE.pgNamespace().NSPNAME.in(getInputSchemata()))
                    .and(PG_TYPE.OID.in(select(PG_ENUM.ENUMTYPID).from(PG_ENUM)))
                    .orderBy(
                        PG_TYPE.pgNamespace().NSPNAME,
                        PG_TYPE.TYPNAME)
                    .fetch(mapping(Identifier::new))
            ) {
                DefaultEnumDefinition definition = null;

                for (String label : enumLabels(type.schema, type.name)) {
                    SchemaDefinition schema = getSchema(type.schema);
                    String typeName = String.valueOf(type.name);

                    if (definition == null || !definition.getName().equals(typeName)) {
                        definition = new DefaultEnumDefinition(schema, typeName, type.comment);
                        result.add(definition);
                    }

                    definition.addLiteral(label);
                }
            }
        }

        return result;
    }

    @Override
    protected List<DomainDefinition> getDomains0() throws SQLException {
        Map<Name, DefaultDomainDefinition> result = new LinkedHashMap<>();

        if (existAll(PG_CONSTRAINT, PG_TYPE)) {
            PgConstraint c = PG_CONSTRAINT.as("c");
            PgType d = PG_TYPE.as("d");
            PgType b = PG_TYPE.as("b");

            Field<String[]> src = field(name("domains", "src"), String[].class);
            Field<String> constraintDef = field("pg_get_constraintdef({0})", VARCHAR, c.OID);

            for (Record record : create()
                    .withRecursive("domains",
                        "domain_id",
                        "base_id",
                        "typbasetype",
                        "conname",
                        "src"
                    )
                    .as(
                         select(
                             d.OID,
                             d.OID,
                             d.TYPBASETYPE,
                             c.CONNAME,

                             // [#17489] PG 17 added NOT NULL constraints for domains to this table
                             when(c.OID.isNotNull().and(c.CONTYPE.ne(inline("n"))), array(constraintDef))
                         )
                        .from(d)
                        .leftJoin(c)
                            .on(d.OID.eq(c.CONTYPID))
                        .where(d.TYPTYPE.eq("d"))
                        .and(d.pgNamespace().NSPNAME.in(getInputSchemata()))
                    .unionAll(
                         select(
                             field(name("domains", "domain_id"), Long.class),
                             d.OID,
                             d.TYPBASETYPE,
                             c.CONNAME,

                             // [#17489] PG 17 added NOT NULL constraints for domains to this table
                             when(c.CONBIN.isNull().or(c.CONTYPE.ne(inline("n"))), src)
                             .else_(arrayAppend(src, constraintDef))
                         )
                        .from(name("domains"))
                        .join(d)
                            .on(field(name("domains", d.TYPBASETYPE.getName())).eq(d.OID))
                        .leftJoin(c)
                            .on(d.OID.eq(c.CONTYPID))
                    ))
                    .select(
                        d.pgNamespace().NSPNAME,
                        d.TYPNAME,
                        d.TYPNOTNULL,
                        d.TYPDEFAULT,
                        b.TYPNAME,

                        // See https://github.com/postgres/postgres/blob/master/src/backend/catalog/information_schema.sql
                        field("information_schema._pg_char_max_length({0}, {1})", INTEGER, d.TYPBASETYPE, d.TYPTYPMOD).as(DOMAINS.CHARACTER_MAXIMUM_LENGTH),

                        // [#15555]
                        coalesce(
                            field("information_schema._pg_datetime_precision({0}, {1})", INTEGER, d.TYPBASETYPE, d.TYPTYPMOD),
                            field("information_schema._pg_numeric_precision({0}, {1})", INTEGER, d.TYPBASETYPE, d.TYPTYPMOD)
                        ).as(DOMAINS.NUMERIC_PRECISION),
                        field("information_schema._pg_numeric_scale({0}, {1})", INTEGER, d.TYPBASETYPE, d.TYPTYPMOD).as(DOMAINS.NUMERIC_SCALE),
                        src)
                    .from(d)
                    .join(name("domains"))
                        .on(field(name("domains", "typbasetype")).eq(0))
                        .and(field(name("domains", "domain_id")).eq(d.OID))
                    .join(b)
                        .on(field(name("domains", "base_id")).eq(b.OID))
                    .where(d.TYPTYPE.eq("d"))
                    .and(d.pgNamespace().NSPNAME.in(getInputSchemata()))
                    .orderBy(d.pgNamespace().NSPNAME, d.TYPNAME, field(name("domains", "conname")))
            ) {

                String schemaName = record.get(d.pgNamespace().NSPNAME);
                String domainName = record.get(d.TYPNAME);
                String[] check = record.get(src);

                DefaultDomainDefinition domain = result.computeIfAbsent(name(schemaName, domainName), k -> {
                    SchemaDefinition schema = getSchema(record.get(d.pgNamespace().NSPNAME));

                    DataTypeDefinition baseType = new DefaultDataTypeDefinition(
                        this,
                        schema,
                        record.get(b.TYPNAME),
                        record.get(DOMAINS.CHARACTER_MAXIMUM_LENGTH),
                        record.get(DOMAINS.NUMERIC_PRECISION),
                        record.get(DOMAINS.NUMERIC_SCALE),
                       !record.get(d.TYPNOTNULL, boolean.class),
                        record.get(d.TYPDEFAULT),
                        name(
                            record.get(d.pgNamespace().NSPNAME),
                            record.get(b.TYPNAME)
                        )
                    );

                    return new DefaultDomainDefinition(
                        schema,
                        record.get(d.TYPNAME),
                        baseType
                    );
                });

                domain.addCheckClause(check);
            }
        }

        return new ArrayList<>(result.values());
    }















































    @Override
    public ResultQuery<Record5<String, String, String, String, String>> identities(List<String> schemas) {
        return create()
            .select(
                COLUMNS.TABLE_CATALOG,
                COLUMNS.TABLE_SCHEMA,
                COLUMNS.TABLE_NAME,
                COLUMNS.COLUMN_NAME,
                when(COLUMNS.IDENTITY_GENERATION.eq(inline("BY DEFAULT")), inline(GenerationMode.BY_DEFAULT.name()))
                    .else_(COLUMNS.IDENTITY_GENERATION).as(COLUMNS.IDENTITY_GENERATION))
            .from(COLUMNS)
            .where(COLUMNS.TABLE_SCHEMA.in(schemas))
            .and(COLUMNS.IS_IDENTITY.eq(inline("YES")))
            .orderBy(
                COLUMNS.TABLE_CATALOG,
                COLUMNS.TABLE_SCHEMA,
                COLUMNS.TABLE_NAME,
                COLUMNS.ORDINAL_POSITION);
    }

    @Override
    public ResultQuery<Record6<String, String, String, String, String, String>> generators(List<String> schemas) {

        // [#20537] Without pg_attribute.attgenerated, there are no generated columns
        if (!hasAttgenerated())
            return null;

        // [#20537] Avoid information_schema.columns, which is expensive to
        //          evaluate, especially on YugabyteDB
        Field<String> schema = PG_ATTRIBUTE.pgClass().pgNamespace().NSPNAME;
        Field<String> table = PG_ATTRIBUTE.pgClass().RELNAME;

        return create()
            .select(
                currentCatalog().as(COLUMNS.TABLE_CATALOG),
                schema.as(COLUMNS.TABLE_SCHEMA),
                table.as(COLUMNS.TABLE_NAME),
                PG_ATTRIBUTE.ATTNAME.as(COLUMNS.COLUMN_NAME),
                field("pg_get_expr({0}, {1})", VARCHAR, PG_ATTRDEF.ADBIN, PG_ATTRDEF.ADRELID).as(COLUMNS.GENERATION_EXPRESSION),
                when(PG_ATTRIBUTE.ATTGENERATED.eq(inline("s")), inline(GenerationOption.STORED.name()))
                .when(PG_ATTRIBUTE.ATTGENERATED.eq(inline("v")), inline(GenerationOption.VIRTUAL.name())))
            .from(PG_ATTRIBUTE)
            .join(PG_ATTRDEF)
                .on(PG_ATTRDEF.ADRELID.eq(PG_ATTRIBUTE.ATTRELID))
                .and(PG_ATTRDEF.ADNUM.eq(PG_ATTRIBUTE.ATTNUM))
            .where(schema.in(schemas))
            .and(PG_ATTRIBUTE.ATTGENERATED.in(inline("s"), inline("v")))
            .and(PG_ATTRIBUTE.ATTNUM.gt(inline((short) 0)))
            .and(not(PG_ATTRIBUTE.ATTISDROPPED))
            .orderBy(schema, table, PG_ATTRIBUTE.ATTNUM);
    }

    /**
     * The generated columns query based on <code>information_schema.columns</code>,
     * for dialects whose <code>pg_catalog</code> doesn't support the
     * {@link #generators(List)} query.
     */
    protected final ResultQuery<Record6<String, String, String, String, String, String>> generatorsFromInformationSchema(List<String> schemas) {
        Field<String> generationExpression = COLUMNS.GENERATION_EXPRESSION;
        Field<String> attgenerated = PG_ATTRIBUTE.ATTGENERATED;

        generationExpression = generationExpression(generationExpression);
        attgenerated = attgenerated(attgenerated);

        return create()
            .select(
                COLUMNS.TABLE_CATALOG,
                COLUMNS.TABLE_SCHEMA,
                COLUMNS.TABLE_NAME,
                COLUMNS.COLUMN_NAME,
                generationExpression.as(COLUMNS.GENERATION_EXPRESSION),
                when(attgenerated.eq(inline("s")), inline(GenerationOption.STORED.name()))
                .when(attgenerated.eq(inline("v")), inline(GenerationOption.VIRTUAL.name())))
            .from(COLUMNS)
            .join(PG_ATTRIBUTE)
                .on(PG_ATTRIBUTE.ATTNAME.eq(COLUMNS.COLUMN_NAME))
                .and(PG_ATTRIBUTE.pgClass().RELNAME.eq(COLUMNS.TABLE_NAME))
                .and(PG_ATTRIBUTE.pgClass().pgNamespace().NSPNAME.eq(COLUMNS.TABLE_SCHEMA))
            .where(COLUMNS.TABLE_SCHEMA.in(schemas))
            .and(attgenerated.in(inline("s"), inline("v")))
            .orderBy(COLUMNS.ORDINAL_POSITION);
    }

    @Override
    protected List<XMLSchemaCollectionDefinition> getXMLSchemaCollections0() throws SQLException {
        List<XMLSchemaCollectionDefinition> result = new ArrayList<>();
        return result;
    }

    @Override
    protected List<UDTDefinition> getUDTs0() throws SQLException {
        List<UDTDefinition> result = new ArrayList<>();

        // [#2736] This table is unavailable in Amazon Redshift
        if (exists(ATTRIBUTES)) {
            for (Identifier udt : create()
                    .select(
                        PG_CLASS.pgNamespace().NSPNAME,
                        PG_CLASS.RELNAME,
                        PG_DESCRIPTION.DESCRIPTION)
                    .from(PG_CLASS)
                    .leftJoin(PG_TYPE)
                        .on(PG_CLASS.RELTYPE.eq(PG_TYPE.OID))
                    .leftJoin(PG_DESCRIPTION)
                        .on(PG_TYPE.OID.eq(PG_DESCRIPTION.OBJOID))
                        .and(PG_DESCRIPTION.CLASSOID.eq(field("'pg_type'::regclass", BIGINT)))
                        .and(PG_DESCRIPTION.OBJSUBID.eq(0))
                    .where(PG_CLASS.RELKIND.eq(inline("c")))
                    .and(PG_CLASS.pgNamespace().NSPNAME.in(getInputSchemata()))
                    .orderBy(
                        PG_CLASS.pgNamespace().NSPNAME,
                        PG_CLASS.RELNAME)
                    .fetch(mapping(Identifier::new))) {

                SchemaDefinition schema = getSchema(udt.schema);

                if (schema != null)
                    result.add(new PostgresUDTDefinition(schema, udt.name, null));
            }
        }

        return result;
    }

    @Override
    protected List<ArrayDefinition> getArrays0() throws SQLException {
        List<ArrayDefinition> result = new ArrayList<>();
        return result;
    }

    @Override
    protected List<RoutineDefinition> getRoutines0() throws SQLException {
        List<RoutineDefinition> result = new ArrayList<>();

        if (!canUseRoutines())
            return result;

        Routines r1 = ROUTINES.as("r1");
        PgType retT = PG_TYPE.as("rett");

        // [#7785] The pg_proc.proisagg column has been replaced incompatibly in PostgreSQL 11
        Field<Boolean> isAgg = (is11()
            ? PG_PROC.PROKIND.eq(inline("a"))
            : field("{0}.proisagg", SQLDataType.BOOLEAN, PG_PROC)
        ).as("is_agg");
        Field<String> routineType = r1.ROUTINE_TYPE;





        return
        create().select(
                r1.ROUTINE_SCHEMA,
                r1.ROUTINE_NAME,
                r1.SPECIFIC_NAME,
                routineType.as(r1.ROUTINE_TYPE),

                when(r1.DATA_TYPE.eq(inline("USER-DEFINED")).and(r1.TYPE_UDT_NAME.eq(inline("geometry"))), inline("geometry"))

                // Ignore the data type when there is at least one out parameter
                .when(canCombineArrays()
                    ? condition("{0} && ARRAY['o','b']::\"char\"[]", PG_PROC.PROARGMODES)
                    : falseCondition(), inline("void"))

                .when(r1.DATA_TYPE.eq(inline("ARRAY")), substring(r1.TYPE_UDT_NAME, inline(2)).concat(inline(" ARRAY")))
                .else_(r1.DATA_TYPE).as("data_type"),

                r1.CHARACTER_MAXIMUM_LENGTH,

                // [#12048] TODO: Maintain whether we know the precision or not
                when(r1.NUMERIC_PRECISION.isNull().and(r1.DATA_TYPE.in(
                    inline("time"),
                    inline("timetz"),
                    inline("time without time zone"),
                    inline("time with time zone"),
                    inline("timestamp"),
                    inline("timestamptz"),
                    inline("timestamp without time zone"),
                    inline("timestamp with time zone"))), inline(6))
                .else_(r1.NUMERIC_PRECISION).as(r1.NUMERIC_PRECISION),
                r1.NUMERIC_SCALE,
                r1.TYPE_UDT_SCHEMA,
                when(r1.DATA_TYPE.eq(inline("ARRAY")), substring(r1.TYPE_UDT_NAME, inline(2)))
                    .else_(r1.TYPE_UDT_NAME).as(r1.TYPE_UDT_NAME),

                // Calculate overload index if applicable
                when(
                    count().over(partitionBy(r1.ROUTINE_SCHEMA, r1.ROUTINE_NAME)).gt(one()),
                    rowNumber().over(partitionBy(r1.ROUTINE_SCHEMA, r1.ROUTINE_NAME).orderBy(

                        // [#9754] To stabilise overload calculation, we use the type signature
                        // replace(field("pg_get_function_arguments({0})", VARCHAR, PG_PROC.OID), inline('"'), inline("")),
                        r1.SPECIFIC_NAME
                    ))
                ).as("overload"),

                isAgg)
            .from(r1)

            // [#3375] Exclude table-valued functions as they're already generated as tables
            .join(PG_PROC)
                .on(PG_PROC.pgNamespace().NSPNAME.eq(r1.SPECIFIC_SCHEMA))
                .and(nameconcatoid(r1))
            .leftJoin(retT).on(PG_PROC.PRORETTYPE.eq(retT.OID))
            .where(r1.ROUTINE_SCHEMA.in(getInputSchemata()))
            .and(tableValuedFunctionsAsRoutines()
                    ? noCondition()
                    : condition(not(PG_PROC.PRORETSET)))
            .and(!getIncludeTriggerRoutines()
                    ? r1.DATA_TYPE.isDistinctFrom(inline("trigger"))
                    : noCondition())
            .orderBy(
                r1.ROUTINE_SCHEMA.asc(),
                r1.ROUTINE_NAME.asc(),
                field(name("overload")).asc())
            .collect(mapping(r -> new PostgresRoutineDefinition(this, r), Collectors.<RoutineDefinition>toList()));
    }

    protected Condition nameconcatoid(Routines r1) {
        return is12()
              ? condition("nameconcatoid({0}, {1}) = {2}", PG_PROC.PRONAME, PG_PROC.OID, r1.SPECIFIC_NAME)
              : PG_PROC.PRONAME.concat("_").concat(PG_PROC.OID).eq(r1.SPECIFIC_NAME);
    }

    @Override
    protected List<PackageDefinition> getPackages0() throws SQLException {
        List<PackageDefinition> result = new ArrayList<>();
        return result;
    }

    @Override
    protected DSLContext create0() {
        return DSL.using(getConnection(), SQLDialect.POSTGRES);
    }

    boolean is84() {
        if (is84 == null) {
            is84 = configuredDialectIsNotFamilyAndSupports(asList(POSTGRES), () -> {

                // [#2916] Window functions were introduced with PostgreSQL 9.0
                try {
                    create(true)
                        .select(count().over())
                        .fetch();

                    return true;
                }
                catch (DataAccessException e) {
                    return false;
                }
            });
        }

        return is84;
    }

    boolean is94() {

        // [#4254] INFORMATION_SCHEMA.PARAMETERS.PARAMETER_DEFAULT was added
        // in PostgreSQL 9.4 only
        if (is94 == null)
            is94 = configuredDialectIsNotFamilyAndSupports(asList(POSTGRES), () -> exists(PARAMETERS.PARAMETER_DEFAULT));

        return is94;
    }

    boolean is10() {

        // [#7785] pg_sequence was added in PostgreSQL 10 only
        if (is10 == null)
            is10 = configuredDialectIsNotFamilyAndSupports(asList(POSTGRES), () -> exists(PG_SEQUENCE.SEQRELID));

        return is10;
    }

    boolean is11() {

        // [#7785] pg_proc.prokind was added in PostgreSQL 11 only, and
        //         pg_proc.proisagg was removed, incompatibly
        if (is11 == null)
            is11 = configuredDialectIsNotFamilyAndSupports(asList(POSTGRES), () -> exists(PG_PROC.PROKIND));

        return is11;
    }

    boolean is12() {

        // [#11325] column_column_usage was added in PostgreSQL 12 only
        if (is12 == null)
            is12 = configuredDialectIsNotFamilyAndSupports(asList(POSTGRES), () -> exists(table("column_column_usage")));

        return is12;
    }

    boolean is18() {

        // [#20048] pg_cosntraint.conenforced was added in PostgreSQL 18 only
        if (is18 == null)
            is18 = configuredDialectIsNotFamilyAndSupports(asList(POSTGRES), () -> exists(PG_CONSTRAINT.CONENFORCED));

        return is18;
    }

    @Override
    protected boolean exists0(TableField<?, ?> field) {
        return exists1(field, COLUMNS, COLUMNS.TABLE_SCHEMA, COLUMNS.TABLE_NAME, COLUMNS.COLUMN_NAME);
    }

    @Override
    protected boolean exists0(Table<?> table) {
        return exists1(table, TABLES, TABLES.TABLE_SCHEMA, TABLES.TABLE_NAME);
    }



































































    protected Field<String> generationExpression(Field<String> generationExpression) {

        // [#6492] CockroachDB doesn't implement the standard exactly
        return generationExpression;
    }

    protected Field<String> attgenerated(Field<String> attgenerated) {

        // [#6492] CockroachDB doesn't implement the standard exactly
        return is12() ? attgenerated : inline("s");
    }

    /**
     * [#20537] Whether <code>pg_attribute.attgenerated</code> is available,
     * i.e. whether generated columns are supported.
     */
    protected boolean hasAttgenerated() {
        return is12();
    }

    boolean canCombineArrays() {
        if (canCombineArrays == null) {

            // [#7270] The ARRAY && ARRAY operator is not implemented in all PostgreSQL
            //         style databases, e.g. CockroachDB
            try {
                create(true).select(field("array[1, 2] && array[2, 3]")).fetch();
                canCombineArrays = true;
            }
            catch (DataAccessException e) {
                canCombineArrays = false;
            }
        }

        return canCombineArrays;
    }

    boolean canUseTupleInPredicates() {
        if (canUseTupleInPredicates == null) {

            // [#7270] The tuple in predicate is not implemented in all PostgreSQL
            //         style databases, e.g. CockroachDB
            // [#8072] Some database versions might support in, but not not in
            try {
                create(true).select(field("(1, 2) in (select 1, 2)")).fetch();
                create(true).select(field("(1, 2) not in (select 1, 2)")).fetch();
                canUseTupleInPredicates = true;
            }
            catch (DataAccessException e) {
                canUseTupleInPredicates = false;
            }
        }

        return canUseTupleInPredicates;
    }

    protected boolean canUseRoutines() {

        // [#7892] The information_schema.routines table is not available in all PostgreSQL
        //         style databases, e.g. CockroachDB
        if (canUseRoutines == null)
            canUseRoutines = existAll(ROUTINES, PG_PROC);

        return canUseRoutines;
    }

    private List<String> enumLabels(String nspname, String typname) {

        // [#10821] Avoid the cast if pg_enum.enumsortorder is available (PG 9.1+)
        Field<?> orderBy =
            exists(PG_ENUM.ENUMSORTORDER)
          ? PG_ENUM.ENUMSORTORDER

        // [#9511] [#9917] Workaround for regression introduced by avoiding quoting names everywhere
          : field("{0}::{1}", PG_ENUM.ENUMLABEL, sql(name(nspname, typname) + ""));

        if (canCastToEnumType == null) {

            // [#2917] Older versions of PostgreSQL don't support the above cast
            try {
                canCastToEnumType = true;
                return enumLabels(nspname, typname, orderBy);
            }
            catch (DataAccessException e) {
                canCastToEnumType = false;
            }
        }

        return canCastToEnumType ? enumLabels(nspname, typname, orderBy) : enumLabels(nspname, typname, PG_ENUM.ENUMLABEL);
    }

    private List<String> enumLabels(String nspname, String typname, Field<?> orderBy) {
        return
        create().select(PG_ENUM.ENUMLABEL)
                .from(PG_ENUM)
                .where(PG_ENUM.pgType().pgNamespace().NSPNAME.eq(nspname))
                .and(PG_ENUM.pgType().TYPNAME.eq(typname))
                .orderBy(orderBy)
                .collect(intoList());
    }

    /**
     * Translate the DATA_TYPE = 'ARRAY' to the UDT_NAME in standard SQL form,
     * for multi dimensional arrays.
     */
    Field<String> arrayDataType(Field<String> dataType, Field<String> udtName, Field<Short> dims) {
        return when(dataType.eq(inline("ARRAY")),
                    substring(udtName, inline(2))
                    .concat(DSL.repeat(inline(" ARRAY"), greatest(coalesce(dims, inline(0)), inline(1)))))
                .else_(dataType);
    }

    /**
     * Translate the DATA_TYPE = 'ARRAY' to the UDT_NAME in standard SQL form,
     * for single dimensional arrays.
     */
    Field<String> arrayDataType(Field<String> dataType, Field<String> udtName) {
        return when(dataType.eq(inline("ARRAY")), substring(udtName, inline(2)).concat(inline(" ARRAY")))
                .else_(dataType);
    }

    /**
     * Translate the UDT_NAME to the base type.
     */
    Field<String> arrayUdtName(Field<String> dataType, Field<String> udtName) {
        return when(dataType.eq(inline("ARRAY")), substring(udtName, inline(2)))
                .else_(udtName);
    }
}
