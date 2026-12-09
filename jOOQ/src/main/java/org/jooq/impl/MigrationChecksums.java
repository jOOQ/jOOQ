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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.jooq.ContentType.INCREMENT;
import static org.jooq.ContentType.SCHEMA;
import static org.jooq.ContentType.SCRIPT;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.TreeMap;

import org.jooq.Commit;
import org.jooq.Commits;
import org.jooq.ContentType;
import org.jooq.File;
import org.jooq.exception.DataMigrationVerificationException;
import org.jooq.tools.json.JSONObject;
import org.jooq.tools.json.JSONParser;
import org.jooq.tools.json.ParseException;

import org.jetbrains.annotations.NotNull;

/**
 * [#20810] Utilities to compute and verify checksums of applied
 * {@link Commit} contents.
 *
 * @author Lukas Eder
 */
final class MigrationChecksums {

    /**
     * The content types whose files are checksummed.
     * <p>
     * {@link ContentType#SNAPSHOT} and {@link ContentType#DECREMENT} files
     * don't describe what has been applied by a commit, and may thus be added
     * to already applied commits.
     */
    static final Set<ContentType> TYPES   = EnumSet.of(SCHEMA, INCREMENT, SCRIPT);
    private static final String   DELETED = "deleted";

    /**
     * The checksums of the relevant files of a commit's
     * {@link Commit#delta()}, by {@link File#path()}.
     */
    @NotNull
    static final Map<String, String> checksums(Commit commit) {
        Map<String, String> result = new TreeMap<>();

        for (File file : commit.delta())
            if (TYPES.contains(file.type()))
                result.put(file.path(), checksum(file));

        return result;
    }

    /**
     * The checksum of a file, based on its type and content.
     * <p>
     * Line endings are normalised, in order to prevent false positives from
     * e.g. <code>git config core.autocrlf</code>.
     */
    @NotNull
    static final String checksum(File file) {
        return file.content() == null
            ? DELETED
            : sha256(file.type().name() + "\n" + file.content().replace("\r\n", "\n").replace('\r', '\n'));
    }

    private static final String sha256(String string) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(string.getBytes(UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);

            for (byte b : digest)
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));

            return sb.toString();
        }
        catch (NoSuchAlgorithmException e) {
            throw new DataMigrationVerificationException("SHA-256 is not available", e);
        }
    }

    /**
     * A commit and all of its ancestors.
     */
    @NotNull
    static final Set<Commit> ancestors(Commit commit) {
        Set<Commit> result = new LinkedHashSet<>();
        Deque<Commit> stack = new ArrayDeque<>();
        stack.push(commit);

        while (!stack.isEmpty()) {
            Commit c = stack.pop();

            if (result.add(c))
                for (Commit parent : c.parents())
                    stack.push(parent);
        }

        return result;
    }

    /**
     * The checksums of the commits that are applied when migrating from one
     * commit to another, in JSON format.
     *
     * @param all Whether all commits up to <code>to</code> should be included,
     *            rather than just the ones that weren't already applied at
     *            <code>from</code>.
     */
    @NotNull
    static final String json(Commit from, Commit to, boolean all) {
        Set<Commit> applied = ancestors(to);

        if (!all)
            applied.removeAll(ancestors(from));

        Map<String, Object> result = new TreeMap<>();

        // Invalid commits are mutable by definition, e.g. uncommitted changes
        for (Commit commit : applied)
            if (commit.valid())
                result.put(commit.id(), checksums(commit));

        return JSONObject.toJSONString(result);
    }

    /**
     * Parse checksums from JSON format, as produced by
     * {@link #json(Commit, Commit, boolean)}.
     */
    @NotNull
    static final Map<String, Map<String, String>> parse(String json) {
        Map<String, Map<String, String>> result = new LinkedHashMap<>();

        try {
            Object parsed = new JSONParser().parse(json);

            if (parsed instanceof Map<?, ?> commits) {
                for (Entry<?, ?> commit : commits.entrySet()) {
                    Map<String, String> files = new TreeMap<>();

                    if (commit.getValue() instanceof Map<?, ?> m)
                        for (Entry<?, ?> file : m.entrySet())
                            files.put(String.valueOf(file.getKey()), String.valueOf(file.getValue()));

                    result.put(String.valueOf(commit.getKey()), files);
                }
            }
        }
        catch (ParseException e) {
            throw new DataMigrationVerificationException("Cannot parse checksums from history: " + json, e);
        }

        return result;
    }

    /**
     * [#20829] Whether checksums have been recorded for all the valid commits
     * that are applied at the <code>current</code> commit, such that
     * {@link #mismatches(Map, Iterable, Commit)} can prove that their
     * migration specification hasn't been modified.
     */
    static final boolean recordedAll(Map<String, Map<String, String>> recorded, Commit current) {
        for (Commit commit : ancestors(current))
            if (commit.valid() && !recorded.containsKey(commit.id()))
                return false;

        return true;
    }

    /**
     * [#20845] Find commits that have been added to the graph before commits
     * that had already been applied, e.g. a file based commit without explicit
     * parents, whose ID sorts between the IDs of applied commits. Such commits
     * are ancestors of the <code>current</code> commit, but have never been
     * applied.
     * <p>
     * Each record of a successful migration from <code>F</code> to
     * <code>T</code> contains the checksums of the valid commits in
     * <code>ancestors(T) - ancestors(F)</code>, or in <code>ancestors(T)</code>
     * for baselines and initial migrations, see
     * {@link #json(Commit, Commit, boolean)}. A valid commit that is in that
     * set now, but not in the record, wasn't part of the graph when the record
     * was written. Records from before checksums were recorded are ignored.
     *
     * @return The added commits, mapped to the already applied commits that
     *         they were added before.
     */
    @NotNull
    static final Map<Commit, Set<Commit>> inserted(List<HistoryRecord> records, Commits commits, Commit current) {
        Map<Commit, Set<Commit>> result = new LinkedHashMap<>();
        Set<Commit> applied = ancestors(current);

        for (HistoryRecord record : records) {
            Commit from = commits.get(record.getMigratedFrom());
            Commit to = commits.get(record.getMigratedTo());

            if (from == null || to == null)
                continue;

            Map<String, Map<String, String>> recorded = parse(record.getChecksums());
            Set<Commit> expected = ancestors(to);

            // Records of baselines and initial migrations contain all applied commits, including the root,
            // which is always an ancestor of the "from" commit of other records
            if (!recorded.containsKey(commits.root().id()))
                expected.removeAll(ancestors(from));

            // Report the oldest commits first, ancestors() starts from the youngest
            List<Commit> oldestFirst = new ArrayList<>(expected);
            Collections.reverse(oldestFirst);

            for (Commit commit : oldestFirst) {
                if (commit.valid() && !recorded.containsKey(commit.id()) && applied.contains(commit)) {
                    Set<Commit> before = result.computeIfAbsent(commit, c -> new LinkedHashSet<>());

                    for (Commit child : expected)
                        if (recorded.containsKey(child.id()) && child.parents().contains(commit))
                            before.add(child);

                    // E.g. if several commits have been added in a row
                    if (before.isEmpty())
                        before.add(to);
                }
            }
        }

        return result;
    }

    /**
     * Compare the recorded checksums with the actual checksums of the commits
     * that are applied at the <code>current</code> commit.
     * <p>
     * Commits without recorded checksums (e.g. from before checksums were
     * recorded) and invalid commits aren't verified.
     *
     * @return A description of each mismatch, or an empty list if there are no
     *         mismatches.
     */
    @NotNull
    static final List<String> mismatches(Map<String, Map<String, String>> recorded, Iterable<? extends Commit> commits, Commit current) {
        List<String> result = new ArrayList<>();
        Set<Commit> applied = ancestors(current);

        // Iterate the commits graph to produce a deterministic order of mismatches
        for (Commit commit : commits) {
            if (!applied.contains(commit) || !commit.valid())
                continue;

            Map<String, String> expected = recorded.get(commit.id());

            if (expected == null)
                continue;

            Map<String, String> actual = checksums(commit);

            for (Entry<String, String> e : expected.entrySet()) {
                String a = actual.get(e.getKey());

                if (a == null)
                    result.add("Commit " + commit.id() + ": File " + e.getKey() + " was removed from the commit");
                else if (!a.equals(e.getValue()))
                    result.add("Commit " + commit.id() + ": File " + e.getKey() + " was modified");
            }

            for (String path : actual.keySet())
                if (!expected.containsKey(path))
                    result.add("Commit " + commit.id() + ": File " + path + " was added to the commit");
        }

        return result;
    }
}
