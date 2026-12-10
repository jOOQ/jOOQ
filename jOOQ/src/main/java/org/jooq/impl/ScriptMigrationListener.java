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

import static java.util.Collections.emptyList;

import java.util.List;
import java.util.Map;

import org.jooq.File;
import org.jooq.MigrationContext;
import org.jooq.MigrationListener;
import org.jooq.impl.DefaultParseContext.IgnoreQuery;
import org.jooq.tools.JooqLogger;

/**
 * [#20830] A {@link MigrationListener} that executes the listener scripts
 * of a migration directory on each event.
 * <p>
 * Listener scripts are executed like {@link org.jooq.ContentType#SCRIPT}
 * files, i.e. without being parsed or interpreted, in the migration's
 * transaction.
 *
 * @author Lukas Eder
 */
final class ScriptMigrationListener implements MigrationListener {

    private static final JooqLogger       log = JooqLogger.getLogger(ScriptMigrationListener.class);
    private final Map<String, List<File>> scripts;

    ScriptMigrationListener(Map<String, List<File>> scripts) {
        this.scripts = scripts;
    }

    private final void execute(MigrationContext ctx, String event) {
        for (File script : scripts.getOrDefault(event, emptyList())) {
            if (log.isDebugEnabled())
                log.debug("Executing listener script", script.path());

            // [#20831] Listener scripts support migration properties, like other migration files
            new IgnoreQuery(MigrationProperties.substitute(ctx.configuration(), script.path(), script.content()), ctx.configuration()).execute();
        }
    }

    @Override
    public final void migrationStart(MigrationContext ctx) {
        execute(ctx, "migrationStart");
    }

    @Override
    public final void migrationEnd(MigrationContext ctx) {
        execute(ctx, "migrationEnd");
    }

    @Override
    public final void migrationFailure(MigrationContext ctx) {
        execute(ctx, "migrationFailure");
    }

    @Override
    public final void queriesStart(MigrationContext ctx) {
        execute(ctx, "queriesStart");
    }

    @Override
    public final void queriesEnd(MigrationContext ctx) {
        execute(ctx, "queriesEnd");
    }

    @Override
    public final void queryStart(MigrationContext ctx) {
        execute(ctx, "queryStart");
    }

    @Override
    public final void queryEnd(MigrationContext ctx) {
        execute(ctx, "queryEnd");
    }
}
