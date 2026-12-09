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

import static java.lang.Boolean.TRUE;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.jooq.Configuration;
import org.jooq.conf.MigrationProperty;
import org.jooq.conf.Settings;
import org.jooq.exception.DataMigrationVerificationException;

/**
 * [#20831] Substitution of <code>${…}</code> placeholders in migration
 * files.
 * <p>
 * The supported placeholders are:
 * <ul>
 * <li><code>${name}</code>: A property from
 * {@link org.jooq.conf.Settings#getMigrationProperties()}.</li>
 * <li><code>${prop:name}</code>: A Java system property.</li>
 * <li><code>${env:name}</code>: An environment variable.</li>
 * </ul>
 * <p>
 * A placeholder can be escaped as <code>$${name}</code>, which produces the
 * literal text <code>${name}</code>. Unresolved placeholders produce a
 * {@link DataMigrationVerificationException}.
 *
 * @author Lukas Eder
 */
final class MigrationProperties {

    static final String PREFIX_SYSTEM_PROPERTY = "prop:";
    static final String PREFIX_ENVIRONMENT     = "env:";

    /**
     * The {@link Settings} and the per-migration properties (see
     * {@link org.jooq.Migration#property(String, String)}) of the migration
     * that is currently being computed or executed on this thread, if any.
     * <p>
     * Commits substitute placeholders using their own {@link Configuration},
     * which is shared by all migrations of a commit graph. A migration's own
     * properties are made available to them via this scope.
     */
    private static final ThreadLocal<MigrationScope> MIGRATION_SCOPE = new ThreadLocal<>();

    /**
     * A migration's {@link Settings}, and its per-migration properties, which
     * take precedence over {@link Settings#getMigrationProperties()}.
     */
    private record MigrationScope(Settings settings, Map<String, String> properties) {}

    /**
     * Run an action in the scope of a migration, whose properties take
     * precedence over those of the commits.
     */
    static final <T> T scoped(Settings migrationSettings, Map<String, String> migrationProperties, Supplier<T> action) {
        MigrationScope previous = MIGRATION_SCOPE.get();
        MIGRATION_SCOPE.set(new MigrationScope(migrationSettings, migrationProperties));

        try {
            return action.get();
        }
        finally {
            if (previous == null)
                MIGRATION_SCOPE.remove();
            else
                MIGRATION_SCOPE.set(previous);
        }
    }

    /**
     * Run an action in the scope of a migration.
     */
    static final void scoped(Settings migrationSettings, Map<String, String> migrationProperties, Runnable action) {
        scoped(migrationSettings, migrationProperties, () -> {
            action.run();
            return null;
        });
    }

    /**
     * Validate a property name for {@link org.jooq.Migration#property(String, String)}.
     */
    static final String validName(String name) {
        if (name == null)
            throw new IllegalArgumentException("Migration property name must not be null");
        if (name.startsWith(PREFIX_SYSTEM_PROPERTY) || name.startsWith(PREFIX_ENVIRONMENT))
            throw new IllegalArgumentException("Migration property name must not start with " + PREFIX_SYSTEM_PROPERTY + " or " + PREFIX_ENVIRONMENT + ": " + name);

        return name;
    }

    /**
     * Substitute all placeholders in a migration file's content.
     *
     * @param configuration The configuration providing the properties.
     * @param path The path of the file, for error messages, or
     *            <code>null</code> if unknown.
     * @param content The content, or <code>null</code> for deleted files.
     */
    static final String substitute(Configuration configuration, String path, String content) {
        if (content == null || content.indexOf("${") < 0)
            return content;

        MigrationScope scope = MIGRATION_SCOPE.get();
        boolean ignoreUnresolved = TRUE.equals(configuration.settings().isMigrationIgnoreUnresolvedProperties())
            || scope != null && TRUE.equals(scope.settings().isMigrationIgnoreUnresolvedProperties());

        Map<String, String> properties = null;
        StringBuilder sb = new StringBuilder(content.length());
        int length = content.length();

        for (int i = 0; i < length; i++) {
            char c = content.charAt(i);

            // Escaped placeholder: $${...} produces ${...}
            if (c == '$' && i + 2 < length && content.charAt(i + 1) == '$' && content.charAt(i + 2) == '{') {
                sb.append('$');
                i++;
            }
            else if (c == '$' && i + 1 < length && content.charAt(i + 1) == '{') {
                int end = content.indexOf('}', i + 2);

                if (end < 0) {

                    // [#20831] Retain the rest of the content as it is
                    if (ignoreUnresolved) {
                        sb.append(content, i, length);
                        break;
                    }

                    throw new DataMigrationVerificationException("Unterminated migration property placeholder" + in(path) + ": " + content.substring(i));
                }

                if (properties == null)
                    properties = properties(configuration, scope);

                String value = resolve(properties, path, content.substring(i + 2, end), ignoreUnresolved);

                // [#20831] Retain unresolved placeholders as they are
                if (value == null)
                    sb.append(content, i, end + 1);
                else
                    sb.append(value);

                i = end;
            }
            else
                sb.append(c);
        }

        return sb.toString();
    }

    private static final String in(String path) {
        return path == null ? "" : " in " + path;
    }

    private static final Map<String, String> properties(Configuration configuration, MigrationScope scope) {
        Map<String, String> result = new HashMap<>();
        properties(result, configuration.settings());

        // [#20831] The migration's properties take precedence over the commits' properties,
        //          and Migration.property() takes precedence over Settings.migrationProperties
        if (scope != null) {
            properties(result, scope.settings());

            for (Map.Entry<String, String> e : scope.properties().entrySet())
                result.put(e.getKey(), e.getValue() == null ? "" : e.getValue());
        }

        return result;
    }

    private static final void properties(Map<String, String> result, Settings settings) {
        for (MigrationProperty p : settings.getMigrationProperties())
            if (p.getName() != null)
                result.put(p.getName(), p.getValue() == null ? "" : p.getValue());
    }

    private static final String resolve(Map<String, String> properties, String path, String name, boolean ignoreUnresolved) {
        String result;

        if (name.startsWith(PREFIX_SYSTEM_PROPERTY))
            result = System.getProperty(name.substring(PREFIX_SYSTEM_PROPERTY.length()));
        else if (name.startsWith(PREFIX_ENVIRONMENT))
            result = System.getenv(name.substring(PREFIX_ENVIRONMENT.length()));
        else
            result = properties.get(name);

        if (result == null && !ignoreUnresolved)
            throw new DataMigrationVerificationException(
                """
                Unresolved migration property: ${{property}}{in}.

                Possible remedies:
                - Configure the property using Settings.migrationProperties (or the properties parameter of
                  the Maven plugin), or Migration.property(), if it is a ${name} placeholder.
                - Set the Java system property, if it is a ${prop:name} placeholder.
                - Set the environment variable, if it is an ${env:name} placeholder.
                - Escape the placeholder as $${...}, if it is not supposed to be substituted.
                - Use Settings.migrationIgnoreUnresolvedProperties to retain all unresolved placeholders as they are.
                """.replace("{property}", name)
                   .replace("{in}", in(path))
            );

        return result;
    }
}
