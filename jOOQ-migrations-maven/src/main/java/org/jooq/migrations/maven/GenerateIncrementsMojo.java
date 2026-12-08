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
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jooq.Commit;
import org.jooq.Commits;
import org.jooq.Configuration;
import org.jooq.ContentType;
import org.jooq.FilePattern;
import org.jooq.MigrationConflict;
import org.jooq.Migrations;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;

/**
 * Generate explicit {@link ContentType#INCREMENT} steps for the
 * {@link ContentType#SCHEMA} steps of the migration source.
 * <p>
 * For each commit whose {@link ContentType#SCHEMA} files produce DDL that jOOQ
 * would otherwise generate at migration time, an
 * <code>[commit id]/increments/[commit id]-generated-increment.sql</code> file is written
 * to the migration directory. Potentially destructive statements in those
 * files are preceded by a {@link MigrationConflict#MARKER} comment, which
 * prevents the migration from being executed until the statement has been
 * reviewed (and replaced, or the marker removed). See
 * {@link Commits#generateIncrements()} for details.
 * <p>
 * This goal doesn't require a database connection. It currently supports only
 * directories of SQL files as migration source.
 *
 * @author Lukas Eder
 */
@Mojo(
    name = "generateIncrements",
    defaultPhase = GENERATE_SOURCES,
    requiresDependencyResolution = TEST,
    threadSafe = true
)
public class GenerateIncrementsMojo extends AbstractMigrationsMojo {

    @Override
    final boolean requiresJdbc() {
        return false;
    }

    @Override
    final void execute0(Configuration configuration) throws Exception {
        if (directory == null)
            throw new MojoExecutionException("Directory was not provided");

        // [#20807] Git based sources can't be modified, as commits are immutable.
        //          Other sources may be supported in the future.
        if (commitProvider != null)
            throw new MojoExecutionException("The generateIncrements goal currently supports only directory based migrations, not: " + commitProvider);

        File dir = file(directory);
        FilePattern sql = new FilePattern().basedir(dir).pattern("**.sql");

        if (sql.collect().isEmpty()) {
            if (!new FilePattern().basedir(dir).pattern("**.xml").collect().isEmpty())
                throw new MojoExecutionException("The generateIncrements goal currently supports only directories of SQL files, not XML files: " + dir);

            getLog().info("No migration files found in: " + dir);
            return;
        }

        Migrations migrations = configuration.dsl().migrations();
        Commits commits = migrations.commits().load(dir);
        Commits generated = commits.generateIncrements();
        Comparator<File> comparator = sql.fileComparator();
        List<GeneratedIncrement> increments = new ArrayList<>();

        // Validate all generated increments first, before writing anything
        for (Commit commit : generated) {
            Set<String> existing = new HashSet<>();

            for (org.jooq.File file : commits.get(commit.id()).delta())
                existing.add(file.path());

            for (org.jooq.File file : commit.delta()) {
                if (existing.contains(file.path()))
                    continue;

                File incrementsDir = new File(commitDirectory(dir, commit.id()), "increments");
                File target = new File(incrementsDir, file.path());

                if (target.exists())
                    throw new MojoExecutionException("Cannot generate increment for commit " + commit.id() + ", file already exists: " + target);

                // [#20807] Increments of a commit are applied in file order, and the generated
                //          increment contains the diff after all the existing increments.
                File[] siblings = incrementsDir.listFiles(f -> f.isFile() && f.getName().endsWith(".sql"));

                if (siblings != null)
                    for (File sibling : siblings)
                        if (comparator.compare(sibling, target) > 0)
                            throw new MojoExecutionException(
                                "Cannot generate increment " + target + " for commit " + commit.id()
                              + ", because the existing increment " + sibling + " would be applied after it. "
                              + "Please rename the existing increments of this commit, such that they're sorted before " + target.getName()
                            );

                increments.add(new GeneratedIncrement(commit.id(), target, file.content()));
            }
        }

        for (GeneratedIncrement increment : increments) {
            increment.target().getParentFile().mkdirs();
            Files.write(increment.target().toPath(), increment.content().getBytes(UTF_8), StandardOpenOption.CREATE_NEW);

            if (increment.content().contains(MigrationConflict.MARKER))
                getLog().warn("Generated increment " + increment.target() + " for commit " + increment.id() + ", which contains conflicts. Please review the file.");
            else
                getLog().info("Generated increment " + increment.target() + " for commit " + increment.id());
        }

        if (increments.isEmpty()) {
            getLog().info("No increments needed to be generated in: " + dir);
        }

        // Re-read the directory to make sure the SCHEMA files don't produce any further diffs
        else {
            Commits reloaded = migrations.commits().load(dir);
            Commits again = reloaded.generateIncrements();

            for (Commit commit : again)
                if (commit.delta().size() > reloaded.get(commit.id()).delta().size())
                    getLog().warn("The SCHEMA files of commit " + commit.id() + " still produce a diff after generating increments. This may be a bug, please consider reporting it here: https://jooq.org/bug");
        }
    }

    private static final record GeneratedIncrement(String id, File target, String content) {}

    /**
     * Find the directory containing the files of a commit.
     * <p>
     * Commits whose files are typed (e.g. {@link ContentType#SCHEMA}) are
     * represented by a directory named after the commit ID, containing a
     * subdirectory per type, such as <code>schemas</code>.
     */
    private static final File commitDirectory(File dir, String id) throws IOException, MojoExecutionException {
        List<Path> candidates;

        try (Stream<Path> s = Files.walk(dir.toPath())) {
            candidates = s
                .filter(Files::isDirectory)
                .filter(p -> p.getFileName() != null && id.equals(p.getFileName().toString()))
                .filter(p -> Files.isDirectory(p.resolve("schemas")))
                .collect(Collectors.toList());
        }

        if (candidates.size() == 1)
            return candidates.get(0).toFile();
        else if (candidates.isEmpty())
            return new File(dir, id);
        else
            throw new MojoExecutionException("Ambiguous directories for commit " + id + ": " + candidates);
    }
}
