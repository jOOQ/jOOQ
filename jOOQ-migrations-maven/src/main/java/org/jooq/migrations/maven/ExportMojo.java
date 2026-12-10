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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.apache.maven.plugins.annotations.LifecyclePhase.GENERATE_SOURCES;
import static org.apache.maven.plugins.annotations.ResolutionScope.TEST;

import java.io.File;
import java.nio.file.Files;

import org.jooq.Migration;

import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * [#20850] Export a migration as SQL to a file, instead of executing it, see
 * {@link Migration#export()}.
 */
@Mojo(
    name = "export",
    defaultPhase = GENERATE_SOURCES,
    requiresDependencyResolution = TEST,
    threadSafe = true
)
public class ExportMojo extends AbstractMigrateMojo {

    /**
     * The file to write the exported SQL to. Relative paths are resolved against
     * the project's base directory.
     */
    @Parameter(
        property = "jooq.migrate.export.file",
        defaultValue = "${project.build.directory}/jooq-migrations/export.sql"
    )
    String file;

    @Override
    final void execute1(Migration migration) throws Exception {
        File target = file(file);
        String sql = migration.export();

        if (target.getParentFile() != null)
            target.getParentFile().mkdirs();

        Files.write(target.toPath(), sql.getBytes(UTF_8));
        getLog().info("Exported migration from " + migration.from().id() + " to " + migration.to().id() + " to: " + target);
    }
}
