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

import org.jooq.Configuration;
import org.jooq.Migrations;

import org.apache.maven.plugins.annotations.Mojo;

/**
 * Release the migration lock, e.g. a stale lock left behind by a crashed
 * migration.
 * <p>
 * <strong>Make sure no other migration is running before releasing the
 * lock.</strong> See {@link Migrations#releaseLock()}.
 *
 * @author Lukas Eder
 */
@Mojo(
    name = "releaseLock",
    defaultPhase = GENERATE_SOURCES,
    requiresDependencyResolution = TEST,
    threadSafe = true
)
public class ReleaseLockMojo extends AbstractMigrationsMojo {

    @Override
    final void execute0(Configuration configuration) throws Exception {
        if (configuration.dsl().migrations().releaseLock())
            getLog().info("Released the migration lock");
        else
            getLog().info("The migration lock was not held by any migration");
    }
}
