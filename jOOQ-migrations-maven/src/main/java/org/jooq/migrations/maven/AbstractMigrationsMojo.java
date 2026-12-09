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

import static org.jooq.tools.StringUtils.defaultIfNull;
import static org.jooq.tools.StringUtils.isBlank;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import org.jooq.CloseableDSLContext;
import org.jooq.CommitProvider;
import org.jooq.Configuration;
import org.jooq.ContentType;
import org.jooq.DSLContext;
import org.jooq.MigrationConflict;
import org.jooq.SQLDialect;
import org.jooq.conf.InterpreterSearchSchema;
import org.jooq.conf.MigrationProperty;
import org.jooq.conf.MigrationSchema;
import org.jooq.conf.Settings;
import org.jooq.impl.DSL;
import org.jooq.impl.DefaultCommitProvider;
import org.jooq.tools.ClassUtils;
import org.jooq.tools.jdbc.JDBCUtils;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

/**
 * A base class for jOOQ Migrations mojos.
 *
 * @author Lukas Eder
 */
abstract class AbstractMigrationsMojo extends AbstractMojo {

    /**
     * The Maven project.
     */
    @Parameter(
        property = "project",
        required = true,
        readonly = true
    )
    MavenProject project;

    /**
     * Whether to skip the execution of the Maven Plugin for this module.
     */
    @Parameter(property = "jooq.migrate.skip")
    boolean      skip;

    /**
     * The JDBC URL to connect to.
     */
    @Parameter(property = "jooq.migrate.jdbc")
    Jdbc        jdbc;

    /**
     * The migration script directory, defaulting to
     * <code>src/main/resources/migrations</code>.
     * <p>
     * Relative paths are resolved against the project's base directory.
     * <p>
     * [#20830] A top level <code>listeners/[event]/</code> directory may contain
     * SQL scripts that are executed on {@link org.jooq.MigrationListener}
     * events, e.g. <code>listeners/migrationEnd/grants.sql</code>.
     */
    @Parameter(
        property = "jooq.migrate.directory",

        // [#20829] A conventional default, so goals work without configuring a directory
        defaultValue = "${project.basedir}/src/main/resources/migrations"
    )
    String       directory;

    /**
     * The script to run before the migration.
     */
    @Parameter(property = "jooq.migrate.setupScript")
    String       setupScript;

    /**
     * The script to run after the migration.
     */
    @Parameter(property = "jooq.migrate.cleanupScript")
    String       cleanupScript;

    /**
     * The schemata that are migrated.
     */
    @Parameter(property = "jooq.migrate.schemata")
    List<MigrationSchema> schemata;

    /**
     * Whether to create a migration schema if it does not exist.
     */
    @Parameter(property = "jooq.migrate.schemataCreateSchemaIfNotExists")
    boolean               schemataCreateSchemaIfNotExists;

    /**
     * The default catalog among the migrated schemata.
     */
    @Parameter(property = "jooq.migrate.defaultCatalog")
    String                defaultCatalog;

    /**
     * The default schema among the migrated schemata.
     */
    @Parameter(property = "jooq.migrate.defaultSchema")
    String                defaultSchema;

    /**
     * The catalog where the history tables are located.
     */
    @Parameter(property = "jooq.migrate.historyCatalog")
    String                historyCatalog;

    /**
     * The schema where the history tables are located.
     */
    @Parameter(property = "jooq.migrate.historySchema")
    String                historySchema;

    /**
     * Whether to create the history schema if it does not exist.
     */
    @Parameter(property = "jooq.migrate.historySchemaCreateSchemaIfNotExists")
    boolean               historySchemaCreateSchemaIfNotExists;

    /**
     * The {@link CommitProvider} implementation, defaulting to {@link DefaultCommitProvider}.
     */
    @Parameter(property = "jooq.migrate.commitProvider")
    String                commitProvider;

    /**
     * The {@link SQLDialect} to use for the migration.
     */
    @Parameter(property = "jooq.migrate.dialect")
    SQLDialect            dialect;

    /**
     * The {@link SQLDialect} to use for interpreting
     * {@link ContentType#SCHEMA}, {@link ContentType#INCREMENT},
     * {@link ContentType#DECREMENT}.
     * <p>
     * This is relevant for interpreting case sensitivity and casing of unquoted
     * identifiers, among other things. This defaults to {@link #dialect}.
     */
    @Parameter(property = "jooq.migrate.interpreterDialect")
    SQLDialect            interpreterDialect;

    /**
     * The {@link SQLDialect} to use for interpreting
     * {@link ContentType#SCHEMA}, {@link ContentType#INCREMENT},
     * {@link ContentType#DECREMENT}.
     * <p>
     * This is relevant for interpreting case sensitivity and casing of unquoted
     * identifiers, among other things. This defaults to {@link #dialect}.
     */
    @Parameter(property = "jooq.migrate.parseDialect")
    SQLDialect            parseDialect;

    /**
     * Whether to automatically apply the
     * {@link Settings#isMigrationRevertUntracked()} flag.
     * <p>
     * <strong>This is a potentially destructive setting. Use at your own risk,
     * preferably not in production!</strong>
     */
    @Parameter(property = "jooq.migrate.revertUntracked")
    boolean revertUntracked;

    /**
     * Whether to automatically apply the
     * {@link Settings#isMigrationIgnoreConflicts()} flag, ignoring all
     * {@link MigrationConflict} instances, e.g. potentially destructive
     * statements that are generated from {@link ContentType#SCHEMA} files.
     * <p>
     * <strong>This is a potentially destructive setting. Use at your own risk,
     * preferably not in production!</strong>
     */
    @Parameter(property = "jooq.migrate.ignoreConflicts")
    boolean ignoreConflicts;

    /**
     * [#9684] Whether to allow undo migrations to an earlier version, see
     * {@link Settings#isMigrationAllowUndo()}.
     * <p>
     * <strong>Undo migrations may drop objects and data. Use at your own risk,
     * preferably not in production!</strong>
     */
    @Parameter(property = "jooq.migrate.allowUndo")
    boolean allowUndo;

    /**
     * [#9684] Whether to allow migrating to invalid commits, see
     * {@link Settings#isMigrationAllowInvalidCommits()}.
     */
    @Parameter(property = "jooq.migrate.allowInvalidCommits")
    boolean allowInvalidCommits;

    /**
     * [#9684] Whether to verify the migration before executing it, see
     * {@link Settings#isMigrationAutoVerification()}. Defaults to
     * <code>true</code>.
     */
    @Parameter(property = "jooq.migrate.autoVerification")
    Boolean autoVerification;

    /**
     * [#9684] The number of seconds to wait for the migration lock, which is
     * held by a concurrent migration, see
     * {@link Settings#getMigrationLockTimeout()}. Defaults to <code>60</code>.
     */
    @Parameter(property = "jooq.migrate.lockTimeout")
    Integer lockTimeout;

    /**
     * [#20831] The properties that are substituted for <code>${name}</code>
     * placeholders in migration files, see
     * {@link Settings#getMigrationProperties()}.
     * <p>
     * Placeholders of the form <code>${prop:name}</code> and
     * <code>${env:name}</code> are substituted by Java system properties and
     * environment variables, respectively, and don't need to be configured
     * here.
     */
    @Parameter
    Map<String, String> properties;

    /**
     * [#20831] Whether unresolved <code>${name}</code> placeholders in
     * migration files should be retained as they are, rather than causing an
     * error, see {@link Settings#isMigrationIgnoreUnresolvedProperties()}.
     */
    @Parameter(property = "jooq.migrate.ignoreUnresolvedProperties")
    boolean ignoreUnresolvedProperties;

    @Override
    public final void execute() throws MojoExecutionException {
        if (skip) {
            getLog().info("Skipping jOOQ migrations");
            return;
        }

        getLog().warn("----------------------------------------------------------------------------------------------------------");
        getLog().warn("WARNING: jOOQ-migrations is an experimental set of features, and not yet documented. USE AT YOUR OWN RISK.");
        getLog().warn("----------------------------------------------------------------------------------------------------------");

        validate();
        ClassLoader oldCL = Thread.currentThread().getContextClassLoader();
        URLClassLoader pluginClassLoader = getClassLoader();

        try {

            // [#2886] Add the surrounding project's dependencies to the current classloader
            Thread.currentThread().setContextClassLoader(pluginClassLoader);

            if (jdbc == null || jdbc.url == null) {
                if (requiresJdbc())
                    throw new MojoExecutionException("JDBC URL is required");

                // [#20807] Some goals work offline, without a database connection
                execute(DSL.using(dialect != null ? dialect : SQLDialect.DEFAULT), false);
            }
            else {
                String driver = driverClass(jdbc);
                if (driver != null)
                    ClassUtils.loadClass(driver).getConstructor().newInstance();

                try (CloseableDSLContext ctx = DSL.using(jdbc.url, defaultIfNull(jdbc.user, jdbc.username), jdbc.password)) {
                    execute(ctx, true);
                }
            }
        }
        catch (MojoExecutionException ex) {
            throw ex;
        }
        catch (Exception ex) {
            throw new MojoExecutionException("Error running jOOQ migration tool", ex);
        }
        finally {

            // [#2886] Restore old class loader
            Thread.currentThread().setContextClassLoader(oldCL);

            // [#7630] Close URLClassLoader to help free resources
            try {
                pluginClassLoader.close();
            }

            // Catch all possible errors to avoid suppressing the original exception
            catch (Throwable e) {
                getLog().error("Couldn't close the classloader.", e);
            }
        }
    }

    /**
     * Validate the goal's parameters before doing anything else.
     */
    void validate() throws MojoExecutionException {}

    /**
     * Adjust the settings of the migration, after all parameters have been
     * applied.
     */
    void settings(Settings settings) {}

    /**
     * Whether this goal requires a JDBC connection.
     */
    boolean requiresJdbc() {
        return true;
    }

    private final void execute(DSLContext ctx, boolean connected) throws Exception {
        if (dialect != null)
            ctx.configuration().set(dialect);

        if (interpreterDialect != null)
            ctx.settings().setInterpreterDialect(interpreterDialect);

        if (parseDialect != null)
            ctx.settings().setParseDialect(parseDialect);

        if (revertUntracked)
            ctx.settings().setMigrationRevertUntracked(revertUntracked);

        if (ignoreConflicts)
            ctx.settings().setMigrationIgnoreConflicts(ignoreConflicts);

        if (allowUndo)
            ctx.settings().setMigrationAllowUndo(allowUndo);

        if (allowInvalidCommits)
            ctx.settings().setMigrationAllowInvalidCommits(allowInvalidCommits);

        if (autoVerification != null)
            ctx.settings().setMigrationAutoVerification(autoVerification);

        if (lockTimeout != null)
            ctx.settings().setMigrationLockTimeout(lockTimeout);

        if (ignoreUnresolvedProperties)
            ctx.settings().setMigrationIgnoreUnresolvedProperties(ignoreUnresolvedProperties);

        // [#20831] Maven doesn't initialise map parameters that aren't configured
        if (properties != null)
            for (Entry<String, String> e : properties.entrySet())
                ctx.settings().getMigrationProperties().add(new MigrationProperty()
                    .withName(e.getKey())
                    .withValue(e.getValue())
                );

        // Initialise Settings
        // ---------------------------------------------------------------------
        // TODO [#9506]: What are accepted constructor signatures?
        if (commitProvider != null)
            ctx.configuration().set((CommitProvider) ClassUtils
                .loadClass(commitProvider)
                .getConstructor(Configuration.class)
                .newInstance(ctx.configuration())
            );

        // [#20813] Maven doesn't initialise list parameters that aren't configured
        if (schemata != null)
            ctx.settings().getMigrationSchemata().addAll(schemata);

        if (defaultCatalog != null || defaultSchema != null) {
            ctx.settings()
                .withMigrationDefaultSchema(new MigrationSchema()
                    .withCatalog(defaultIfNull(defaultCatalog, ""))
                    .withSchema(defaultIfNull(defaultSchema, ""))
                )

                // [#9506] TODO: This should be automatic, even for programmatic usage
                .withInterpreterSearchPath(new InterpreterSearchSchema()
                    .withCatalog(defaultIfNull(defaultCatalog, ""))
                    .withSchema(defaultIfNull(defaultSchema, ""))
                );
        }

        if (historyCatalog != null || historySchema != null)
            ctx.settings().setMigrationHistorySchema(new MigrationSchema()
                .withCatalog(defaultIfNull(historyCatalog, ""))
                .withSchema(defaultIfNull(historySchema, ""))
            );


        ctx.settings()
            .withMigrationSchemataCreateSchemaIfNotExists(schemataCreateSchemaIfNotExists)
            .withMigrationHistorySchemaCreateSchemaIfNotExists(historySchemaCreateSchemaIfNotExists);

        // [#20813] Unnamed constraint differences are ignored by Migration's untracked objects
        //          comparison, both via the API and via this plugin.
        settings(ctx.settings());

        // Initialise connection
        // ---------------------------------------------------------------------
        if (connected && !isBlank(defaultCatalog))
            ctx.setCatalog(defaultCatalog).execute();

        if (connected && !isBlank(defaultSchema))
            ctx.setSchema(defaultSchema).execute();

        // Run migration
        // ---------------------------------------------------------------------
        if (connected && setupScript != null)
            ctx.execute(setupScript);

        execute0(ctx.configuration());

        if (connected && cleanupScript != null)
            ctx.execute(cleanupScript);
    }

    // [#9506] TODO: Move this utility into the library
    final File file(String file) {
        getLog().debug("Reading migrations directory: " + file);
        File f = new File(file);

        if (!f.isAbsolute())
            f = new File(project.getBasedir(), file);

        return f;
    }

    private String driverClass(Jdbc j) {
        String result = j.driver;

        if (result == null) {
            result = JDBCUtils.driver(j.url);
            // [#20829] Don't log the URL, which may contain credentials
            getLog().info("Inferring driver " + result + " from the JDBC URL");
        }

        return result;
    }

    abstract void execute0(Configuration configuration) throws Exception;

    private URLClassLoader getClassLoader() throws MojoExecutionException {
        try {
            List<String> classpathElements = project.getRuntimeClasspathElements();
            List<URL> urls = new ArrayList<>();

            // [#18586] Re-add also plugin dependencies to the plugin class path, explicitly.
            //          E.g. when passing the URL list to the in-memory compilation utility.
            PluginDescriptor d = (PluginDescriptor) getPluginContext().get("pluginDescriptor");
            if (d != null)
                for (URL u : d.getClassRealm().getURLs())
                    urls.add(u);

            for (String e : classpathElements)
                urls.add(new File(e).toURI().toURL());

            return new URLClassLoader(urls.toArray(new URL[0]), getClass().getClassLoader());
        }
        catch (Exception e) {
            throw new MojoExecutionException("Couldn't create a classloader.", e);
        }
    }
}
