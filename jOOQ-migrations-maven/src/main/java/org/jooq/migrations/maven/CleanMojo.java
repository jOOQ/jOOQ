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
package org.jooq.migrations.maven;

import static org.apache.maven.plugins.annotations.LifecyclePhase.GENERATE_SOURCES;
import static org.apache.maven.plugins.annotations.ResolutionScope.TEST;

import org.jooq.Migration;
import org.jooq.conf.Settings;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * Clean the configured schemas, dropping all objects.
 *
 * @author Lukas Eder
 */
@Mojo(
    name = "clean",
    defaultPhase = GENERATE_SOURCES,
    requiresDependencyResolution = TEST,
    threadSafe = true
)
public class CleanMojo extends AbstractMigrateMojo {

    static final String P_CLEAN_ENABLED = "jooq.migrate.cleanEnabled";

    /**
     * Whether the <code>clean</code> goal is enabled.
     * <p>
     * <strong>The <code>clean</code> goal drops all objects of the migrated
     * schemas, by migrating back to the root version.</strong> It is thus
     * disabled by default, and must be enabled explicitly.
     */
    @Parameter(property = P_CLEAN_ENABLED)
    boolean cleanEnabled;

    @Override
    final void validate() throws MojoExecutionException {

        // [#20813] Prevent accidental data loss
        if (!cleanEnabled)
            throw new MojoExecutionException(
                "The clean goal is disabled by default, as it drops all objects of the migrated schemas by migrating back to the root version. "
              + "Set " + P_CLEAN_ENABLED + " to true to enable it."
            );
    }

    @Override
    final void settings(Settings settings) {

        // [#20813] Allow undo for this goal only, before the commits are loaded, instead of mutating
        //          the settings of the loaded commits' configuration.
        settings.setMigrationAllowUndo(true);
    }

    @Override
    final void execute1(Migration migration) throws Exception {
        migration.dsl().migrations().migrateTo(migration.to().root()).execute();
    }
}
