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
package org.jooq.impl;

import static org.jooq.SQLDialect.*;
import static org.jooq.conf.MigrationOnUnsupported.FAIL;
import static org.jooq.conf.MigrationOnUnsupported.LOG;
import static org.jooq.impl.Tools.anyMatch;

import java.util.Set;

import org.jooq.Configuration;
import org.jooq.Context;
import org.jooq.Field;
import org.jooq.Query;
import org.jooq.SQLDialect;
import org.jooq.TableElement;
import org.jooq.conf.MigrationOnUnsupported;
import org.jooq.impl.QOM.CommentOn;
import org.jooq.tools.JooqLogger;
import org.jooq.tools.StringUtils;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * [#20844] A migration compatibility mode, which allows for running the same
 * migration on different dialects, without failing on unsupported,
 * non-essential features, such as comments.
 *
 * @author Lukas Eder
 */
final class MigrationCompatibility {

    private static final JooqLogger      log                          = JooqLogger.getLogger(MigrationCompatibility.class);

    /**
     * A {@link Configuration#data()} key that indicates that inline table
     * comment clauses should be omitted when rendering DDL statements.
     */
    static final String                  DATA_OMIT_TABLE_COMMENTS     = "org.jooq.ddl.omit-table-comments";

    /**
     * A {@link Configuration#data()} key that indicates that inline column
     * comment clauses should be omitted when rendering DDL statements.
     */
    static final String                  DATA_OMIT_COLUMN_COMMENTS    = "org.jooq.ddl.omit-column-comments";

    /**
     * Dialects that don't support <code>COMMENT ON TABLE</code> (or an
     * emulation thereof), see {@link org.jooq.DSLContext#commentOnTable(String)}.
     */
    static final Set<SQLDialect>         NO_SUPPORT_COMMENT_ON_TABLE  = SQLDialect.supportedBy(CUBRID, DERBY, IGNITE, SQLITE);

    /**
     * Dialects that don't support <code>COMMENT ON COLUMN</code> (or an
     * emulation thereof), see {@link org.jooq.DSLContext#commentOnColumn(String)}.
     */
    static final Set<SQLDialect>         NO_SUPPORT_COMMENT_ON_COLUMN = SQLDialect.supportedBy(CUBRID, DERBY, IGNITE, MARIADB, MYSQL, SQLITE);

    /**
     * Dialects that don't support inline table <code>COMMENT</code> clauses in
     * <code>CREATE TABLE</code> statements (or an emulation thereof), see
     * {@link org.jooq.CreateTableCommentStep#comment(String)}.
     */
    static final Set<SQLDialect>         NO_SUPPORT_COMMENT_INLINE_TABLE  = SQLDialect.supportedBy(CUBRID, DERBY, DUCKDB, H2, HSQLDB, IGNITE, SQLITE, TRINO);

    /**
     * Dialects that don't support inline column <code>COMMENT</code> clauses in
     * <code>CREATE TABLE</code> or <code>ALTER TABLE … ADD</code> statements
     * (or an emulation thereof), see {@link Field#comment(String)}.
     */
    static final Set<SQLDialect>         NO_SUPPORT_COMMENT_INLINE_COLUMN = SQLDialect.supportedBy(CUBRID, DERBY, DUCKDB, IGNITE, SQLITE, TRINO);

    private MigrationCompatibility() {}

    /**
     * The effective {@link MigrationOnUnsupported} value for comments.
     *
     * @param defaultValue The value to use if
     *            <code>Settings.migrationOnUnsupportedComments</code> isn't
     *            set.
     */
    @NotNull
    static final MigrationOnUnsupported onUnsupportedComments(Configuration configuration, MigrationOnUnsupported defaultValue) {
        MigrationOnUnsupported result = configuration.settings().getMigrationOnUnsupportedComments();
        return result != null ? result : defaultValue;
    }

    /**
     * Execute a migration query, ignoring unsupported, non-essential features
     * according to the {@link MigrationOnUnsupported} settings.
     *
     * @param configuration The configuration to execute the query with, if it
     *            isn't attached.
     * @return Whether the query has been executed. Otherwise, it was ignored
     *         entirely.
     */
    static final boolean execute(Configuration configuration, MigrationOnUnsupported onUnsupportedComments, Query query) {
        Configuration original = query.configuration();
        Configuration c = configuration(original != null ? original : configuration, onUnsupportedComments, query);

        if (c == null)
            return false;

        query.attach(c);

        try {
            query.execute();
        }
        finally {
            query.attach(original);
        }

        return true;
    }

    /**
     * The {@link Configuration} to execute a migration query with, or
     * <code>null</code> if the query should be ignored entirely.
     */
    @Nullable
    static final Configuration configuration(Configuration configuration, MigrationOnUnsupported onUnsupportedComments, Query query) {
        if (onUnsupportedComments == FAIL)
            return configuration;

        SQLDialect dialect = configuration.dialect();

        if (unsupportedCommentStatement(dialect, query)) {
            if (onUnsupportedComments == LOG && log.isInfoEnabled())
                log.info("Ignoring comment statement, which isn't supported by " + dialect + ": " + render(configuration, query));

            return null;
        }

        boolean omitTableComments = unsupportedInlineTableComment(dialect, query);
        boolean omitColumnComments = unsupportedInlineColumnComments(dialect, query);

        if (omitTableComments || omitColumnComments) {
            if (onUnsupportedComments == LOG && log.isInfoEnabled())
                log.info("Omitting comments from statement, which aren't supported by " + dialect + ": " + render(configuration, query));

            Configuration result = configuration.derive();

            if (omitTableComments)
                result.data(DATA_OMIT_TABLE_COMMENTS, true);
            if (omitColumnComments)
                result.data(DATA_OMIT_COLUMN_COMMENTS, true);

            return result;
        }

        return configuration;
    }

    /**
     * Whether a statement consists of nothing but an unsupported comment.
     */
    static final boolean unsupportedCommentStatement(SQLDialect dialect, Query query) {
        if (query instanceof CommentOn c) {
            if (c.$field() != null)
                return NO_SUPPORT_COMMENT_ON_COLUMN.contains(dialect);
            else if (c.$table() != null)
                return NO_SUPPORT_COMMENT_ON_TABLE.contains(dialect);
        }

        // ALTER TABLE .. COMMENT is rendered as COMMENT ON TABLE in most dialects
        else if (query instanceof AlterTableImpl a && a.$comment() != null)
            return NO_SUPPORT_COMMENT_ON_TABLE.contains(dialect);

        return false;
    }

    /**
     * Whether a statement contains an unsupported inline table comment clause.
     */
    static final boolean unsupportedInlineTableComment(SQLDialect dialect, Query query) {
        return NO_SUPPORT_COMMENT_INLINE_TABLE.contains(dialect)
            && query instanceof CreateTableImpl c
            && c.$comment() != null
            && !StringUtils.isEmpty(c.$comment().getComment());
    }

    /**
     * Whether a statement contains unsupported inline column comment clauses.
     */
    static final boolean unsupportedInlineColumnComments(SQLDialect dialect, Query query) {
        if (!NO_SUPPORT_COMMENT_INLINE_COLUMN.contains(dialect))
            return false;

        if (query instanceof CreateTableImpl c)
            return anyMatch(c.$tableElements(), MigrationCompatibility::hasComment);
        else if (query instanceof AlterTableImpl a)
            return a.$addColumn() != null && hasComment(a.$addColumn())
                || a.$add() != null && anyMatch(a.$add(), MigrationCompatibility::hasComment);
        else
            return false;
    }

    private static final boolean hasComment(TableElement e) {
        return e instanceof Field<?> f && !StringUtils.isEmpty(f.getComment());
    }

    /**
     * Whether inline table comment clauses should be omitted.
     */
    static final boolean omitTableComments(Context<?> ctx) {
        return ctx.configuration().data(DATA_OMIT_TABLE_COMMENTS) != null;
    }

    /**
     * Whether inline column comment clauses should be omitted.
     */
    static final boolean omitColumnComments(Context<?> ctx) {
        return ctx.configuration().data(DATA_OMIT_COLUMN_COMMENTS) != null;
    }

    /**
     * Whether table comments may be missing from a schema, because migrations
     * ignore them as unsupported, either as statements or as inline clauses.
     */
    static final boolean ignoresTableComments(Configuration configuration) {
        return onUnsupportedComments(configuration, FAIL) != FAIL && (
               NO_SUPPORT_COMMENT_ON_TABLE.contains(configuration.dialect())
            || NO_SUPPORT_COMMENT_INLINE_TABLE.contains(configuration.dialect())
        );
    }

    /**
     * Whether column comments may be missing from a schema, because migrations
     * ignore them as unsupported, either as statements or as inline clauses.
     */
    static final boolean ignoresColumnComments(Configuration configuration) {
        return onUnsupportedComments(configuration, FAIL) != FAIL && (
               NO_SUPPORT_COMMENT_ON_COLUMN.contains(configuration.dialect())
            || NO_SUPPORT_COMMENT_INLINE_COLUMN.contains(configuration.dialect())
        );
    }

    private static final String render(Configuration configuration, Query query) {
        return configuration.dsl().renderInlined(query);
    }
}
