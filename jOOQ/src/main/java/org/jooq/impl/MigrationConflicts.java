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

import static org.jooq.ContentType.INCREMENT;
import static org.jooq.ContentType.SCRIPT;
import static org.jooq.MigrationConflict.IGNORE_MARKER;
import static org.jooq.MigrationConflict.MARKER;

import java.util.ArrayList;
import java.util.List;

import org.jooq.DSLContext;
import org.jooq.File;
import org.jooq.MigrationConflict;
import org.jooq.Query;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Utilities to detect {@link MigrationConflict} instances.
 *
 * @author Lukas Eder
 */
final class MigrationConflicts {

    /**
     * A query that has been generated from {@link org.jooq.ContentType#SCHEMA}
     * files (as opposed to having been requested explicitly by the user) using
     * {@link org.jooq.Meta#migrateTo(org.jooq.Meta)}.
     *
     * @param query The generated query.
     * @param file The {@link org.jooq.ContentType#SCHEMA} file that produced the
     *            query, if known.
     * @param ignoreConflicts Whether conflicts produced by this query are
     *            ignored, e.g. because of a {@link MigrationConflict#IGNORE_MARKER}.
     */
    record GeneratedQuery(Query query, File file, boolean ignoreConflicts) {}

    record MigrationConflictImpl(File file, Query query, String message) implements MigrationConflict {
        @Override
        public String toString() {
            return message;
        }
    }

    /**
     * Whether a {@link org.jooq.ContentType#SCHEMA} file contains a
     * {@link MigrationConflict#IGNORE_MARKER}.
     */
    static final boolean ignoresConflicts(File file) {
        return file != null && file.content() != null && file.content().contains(IGNORE_MARKER);
    }

    /**
     * Get the reason why a generated query is potentially destructive, or
     * <code>null</code> if it isn't.
     * <p>
     * [#20807] For now, a statement is considered potentially destructive if
     * it may lose data.
     */
    @Nullable
    static final String reason(Query query) {
        if (query instanceof QOM.DropTable)
            return "DROP TABLE may cause data loss";
        else if (query instanceof QOM.DropSchema)
            return "DROP SCHEMA may cause data loss";
        else if (query instanceof QOM.DropSequence)
            return "DROP SEQUENCE loses the sequence's current value";
        else if (query instanceof QOM.Truncate)
            return "TRUNCATE causes data loss";
        else if (query instanceof AlterTableImpl a) {
            if (!Tools.isEmpty(a.$dropColumns()))
                return "ALTER TABLE .. DROP COLUMN may cause data loss";
            else if (a.$alterColumnType() != null)
                return "ALTER TABLE .. ALTER COLUMN .. SET DATA TYPE may cause data loss or fail due to incompatible data";
            else if (a.$changeColumnType() != null)
                return "ALTER TABLE .. CHANGE COLUMN may cause data loss or fail due to incompatible data";
        }

        return null;
    }

    /**
     * Detect conflicts among generated queries.
     */
    @NotNull
    static final List<MigrationConflict> conflicts(DSLContext ctx, List<GeneratedQuery> generated) {
        List<MigrationConflict> result = new ArrayList<>();

        for (GeneratedQuery g : generated) {
            if (g.ignoreConflicts())
                continue;

            String reason = reason(g.query());

            if (reason != null)
                result.add(new MigrationConflictImpl(
                    g.file(),
                    g.query(),
                    "Potentially destructive statement generated from SCHEMA"
                        + (g.file() != null ? " file " + g.file().path() : "")
                        + ": " + reason + ": " + ctx.renderInlined(g.query())
                ));
        }

        return result;
    }

    /**
     * Detect conflicts flagged by {@link MigrationConflict#MARKER} comments in
     * {@link org.jooq.ContentType#INCREMENT} or
     * {@link org.jooq.ContentType#SCRIPT} files.
     */
    @NotNull
    static final List<MigrationConflict> conflicts(Iterable<? extends File> files) {
        List<MigrationConflict> result = new ArrayList<>();

        for (File file : files) {
            if ((file.type() == INCREMENT || file.type() == SCRIPT) && file.content() != null && file.content().contains(MARKER)) {
                String[] lines = file.content().split("\\r?\\n|\\r");

                for (int i = 0; i < lines.length; i++) {
                    int index = lines[i].indexOf(MARKER);

                    if (index >= 0) {
                        String description = lines[i].substring(index + MARKER.length()).trim();

                        result.add(new MigrationConflictImpl(
                            file,
                            null,
                            "Conflict marker in " + file.type() + " file " + file.path() + " at line " + (i + 1)
                                + (description.isEmpty() ? "" : ": " + description)
                        ));
                    }
                }
            }
        }

        return result;
    }

    /**
     * Render generated queries as {@link org.jooq.ContentType#INCREMENT} file
     * content, flagging potentially destructive queries with a
     * {@link MigrationConflict#MARKER}.
     */
    @NotNull
    static final String increment(DSLContext ctx, String commitId, List<GeneratedQuery> generated) {
        StringBuilder sb = new StringBuilder();

        // [#20807] Don't use the MARKER in this header, as that would be
        //          detected as a conflict
        sb.append("-- Generated by jOOQ from the SCHEMA changes of commit ").append(commitId).append(".\n")
          .append("-- Please review these statements. Potentially destructive statements are preceded\n")
          .append("-- by a conflict marker comment. A migration containing conflict markers cannot be\n")
          .append("-- executed. Replace such statements by something better (e.g. a RENAME instead of\n")
          .append("-- a DROP and ADD), or remove the conflict marker once the statement has been reviewed.\n");

        for (GeneratedQuery g : generated) {
            String reason = g.ignoreConflicts() ? null : reason(g.query());

            sb.append('\n');

            if (reason != null)
                sb.append("-- ").append(MARKER).append(' ').append(reason).append('\n');

            sb.append(ctx.renderInlined(g.query())).append(";\n");
        }

        return sb.toString();
    }
}
