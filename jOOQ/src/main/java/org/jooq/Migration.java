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
package org.jooq;

import java.util.List;

import org.jooq.conf.Settings;
import org.jooq.exception.DataMigrationException;
import org.jooq.exception.DataMigrationVerificationException;

import org.jetbrains.annotations.Blocking;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus.Experimental;

/**
 * An executable migration between two {@link Commit} instances.
 * <p>
 * This type is a {@link Scope} with independent lifecycle and its own
 * {@link #data()} map.
 * <p>
 * This is EXPERIMENTAL functionality and subject to change in future jOOQ
 * versions.
 *
 * @author Lukas Eder
 */
@Experimental
public interface Migration extends Scope {

    /**
     * The version that is being migrated from.
     */
    @NotNull
    Commit from();

    /**
     * The last {@link ContentType#SNAPSHOT} commit that is being migrated from,
     * or <code>null</code> if there's no snapshot.
     * <p>
     * This API is part of a commercial only feature. To use this feature,
     * please use the jOOQ Professional Edition or the jOOQ Enterprise Edition.
     */
    @Nullable
    Commit fromSnapshot();

    /**
     * The version that is being migrated to.
     */
    @NotNull
    Commit to();

    /**
     * The queries that are executed by the migration.
     */
    @NotNull
    Queries queries();

    /**
     * The conflicts produced by this migration.
     * <p>
     * A migration with conflicts cannot be executed, unless conflicts are
     * ignored via {@link Settings#isMigrationIgnoreConflicts()}, or resolved
     * in the migration source. See {@link MigrationConflict} for details.
     * <p>
     * Conflicts are not reported for migrations that undo commits, as those
     * are explicitly opted into via {@link Settings#isMigrationAllowUndo()}.
     */
    @NotNull
    List<MigrationConflict> conflicts();

    /**
     * The queries that describe the untracked schema objects.
     */
    @NotNull
    Queries untracked();

    /**
     * The queries that revert the untracked schema objects.
     */
    @NotNull
    Queries revertUntracked();

    /**
     * Log the most recent versions from the migration history to the configured
     * logger.
     */
    void logHistory() throws DataMigrationVerificationException;

    /**
     * Log the pending migration to the configured logger.
     */
    void logPending() throws DataMigrationVerificationException;

    /**
     * Log the untracked database changes of the migration schemas.
     */
    void logUntracked() throws DataMigrationVerificationException;

    /**
     * Verify the correctness of a migration.
     * <p>
     * Among other things, this verifies that:
     * <ul>
     * <li>The migration doesn't produce any {@link #conflicts()}, unless
     * {@link Settings#isMigrationIgnoreConflicts()} is set.</li>
     * <li>The {@link ContentType#SCHEMA}, {@link ContentType#INCREMENT}, and
     * {@link ContentType#SCRIPT} files of already applied commits haven't been
     * modified, added, or removed since they were applied, by comparing their
     * checksums with the ones recorded in the migration history. Valid commits
     * only are verified. See {@link #baseline()} for how to accept modified
     * checksums.</li>
     * </ul>
     *
     * @throws DataMigrationVerificationException When something went wrong
     *             during the verification of the migration.
     */
    void verify() throws DataMigrationVerificationException;

    /**
     * Set the migration baseline to {@link #to()}.
     * <p>
     * A baseline records the checksums of all the commits up to
     * {@link #to()} in the migration history. Setting a baseline at the
     * currently installed version can thus be used to accept intentional
     * modifications of already applied commits (see {@link #verify()}).
     *
     * @throws DataMigrationVerificationException When something went wrong
     *             during the creation of the baseline.
     */
    void baseline() throws DataMigrationVerificationException;

    /**
     * Apply the migration.
     *
     * @throws DataMigrationException When something went wrong during the
     *             application of the migration.
     */
    @Blocking
    void execute() throws DataMigrationException;
}
