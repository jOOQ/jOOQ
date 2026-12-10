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

import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableCollection;
import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.toList;
import static org.jooq.ContentType.INCREMENT;
import static org.jooq.ContentType.SCRIPT;
import static org.jooq.impl.Tools.anyMatch;
import static org.jooq.impl.Tools.filter;
import static org.jooq.impl.Tools.isEmpty;
import static org.jooq.impl.Tools.map;
import static org.jooq.tools.StringUtils.defaultIfNull;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;

import org.jooq.Commit;
import org.jooq.Commits;
import org.jooq.Configuration;
import org.jooq.ContentType;
import org.jooq.File;
import org.jooq.FilePattern;
import org.jooq.Migrations;
import org.jooq.Source;
import org.jooq.Tag;
import org.jooq.conf.MigrationDefaultContentType;
import org.jooq.conf.SettingsTools;
import org.jooq.exception.DataMigrationVerificationException;
import org.jooq.impl.MigrationConflicts.GeneratedQuery;
import org.jooq.migrations.xml.jaxb.ChangeType;
import org.jooq.migrations.xml.jaxb.CommitType;
import org.jooq.migrations.xml.jaxb.FileType;
import org.jooq.migrations.xml.jaxb.ListenerType;
import org.jooq.migrations.xml.jaxb.MigrationsType;
import org.jooq.migrations.xml.jaxb.ParentType;
import org.jooq.migrations.xml.jaxb.TagType;
import org.jooq.tools.JooqLogger;
import org.jooq.util.jaxb.tools.MiniJAXB;

/**
 * @author Lukas Eder
 */
final class CommitsImpl implements Commits {

    private static final JooqLogger log = JooqLogger.getLogger(CommitsImpl.class);
    final Configuration             configuration;
    final Migrations                migrations;
    final Commit                    root;
    final Map<String, Commit>       commitsById;
    final Map<String, Commit>       commitsByTag;

    /**
     * [#20830] Scripts that are executed on {@link org.jooq.MigrationListener}
     * events, keyed by the event name, e.g. <code>migrationStart</code>.
     */
    final Map<String, List<File>>   listenerScripts;

    CommitsImpl(Configuration configuration, Commit root) {
        this.configuration = configuration;
        this.migrations = configuration.dsl().migrations();
        this.commitsById = new LinkedHashMap<>();
        this.commitsByTag = new LinkedHashMap<>();
        this.listenerScripts = new LinkedHashMap<>();
        this.root = root;

        add(root);
    }

    @Override
    public final Commits add(Commit commit) {
        if (root != commit.root())
            throw new DataMigrationVerificationException("A Commits graph must contain a single graph whose commits all share the same root.");

        Commit duplicate;

        if ((duplicate = commitsById.get(commit.id())) != null)
            throw new DataMigrationVerificationException("Duplicate commit ID already present on commit: " + duplicate);

        for (Tag tag : commit.tags())
            if ((duplicate = commitsByTag.get(tag.id())) != null)
                throw new DataMigrationVerificationException("Duplicate tag " + tag + " already present on commit: " + duplicate);

        commitsById.put(commit.id(), commit);

        for (Tag tag : commit.tags())
            commitsByTag.put(tag.id(), commit);

        if (log.isDebugEnabled())
            log.debug("Commit added", commit);

        return this;
    }

    @Override
    public final Commits addAll(Commit... c) {
        return addAll(asList(c));
    }

    @Override
    public final Commits addAll(Collection<? extends Commit> c) {
        for (Commit commit : c)
            add(commit);

        return this;
    }

    @Override
    public final Commit root() {
        return root;
    }

    @Override
    public final Commit current() {
        return new MigrationImpl(configuration, root).currentCommit();
    }

    @Override
    public final Commit latest() {
        Map<String, Commit> commits = new HashMap<>(commitsById);

        for (Entry<String, Commit> e : commitsById.entrySet())
            for (Commit parent : e.getValue().parents())
                commits.remove(parent.id());

        if (commits.size() == 1)
            return commits.values().iterator().next();
        else
            throw new DataMigrationVerificationException("No latest commit available. There are " + commits.size() + " unmerged branches.");
    }

    @Override
    public final Commit get(String id) {
        Commit result = commitsById.get(id);
        return result != null ? result : commitsByTag.get(id);
    }

    @Override
    public final Iterator<Commit> iterator() {
        return unmodifiableCollection(commitsById.values()).iterator();
    }

    // [#9506] TODO: Formalise this decoding, and make it part of the public API
    final class FileData {
        final FilePattern   pattern;
        final Source        source;
        final String        path;
        final String        id;
        final String        message;
        final String        author;
        final List<TagType> tags;
        final List<String>  parents;
        final ContentType   contentType;

        FileData(FilePattern pattern, Source source) {
            this.pattern = pattern;
            this.source = source;

            // [#9506] TODO: Other naming schemes?
            String name = source.name();

            if (name == null)
                throw new DataMigrationVerificationException("Cannot work with unnamed sources: " + source);

            // [#20829] Remove only the file extension, not any other occurrence of .sql
            String basename = name.endsWith(".sql") ? name.substring(0, name.length() - ".sql".length()) : name;

            // [#9506] File name encoding basedir/[encoding].sql where [encoding] can contain:
            //         - id/schemas/path.sql
            //         - id/increments/[path and message].sql
            //         - id/[path and message].sql
            //         - id.sql
            java.io.File relative = new java.io.File(pattern.path(source.file()));
            java.io.File p1 = relative.getParentFile();
            java.io.File p2 = p1 != null ? p1.getParentFile() : null;

            // [#20829] Deeper nesting would otherwise be silently misinterpreted, e.g.
            //          id/sub/increments/path.sql would be read as commit "sub"
            if (p2 != null && p2.getParentFile() != null)
                throw new DataMigrationVerificationException(
                    "Migration file is nested too deeply: " + relative.getPath() + "\n" + SUPPORTED_LAYOUTS
                );

            this.contentType = p2 == null
                ? defaultContentType()
                : contentType(relative, p1.getName());

            // [#20820] DECREMENT files are usually named like the INCREMENT files they undo, so
            //          their path must be distinct from the INCREMENT file's path within a commit.
            //          Other content types keep their existing paths, which are recorded e.g. in
            //          checksums of the migration history.
            this.path = contentType == ContentType.DECREMENT ? p1.getName() + "/" + name : name;

            this.id = p1 == null
                ? basename
                : p2 == null
                ? p1.getName()
                : p2.getName();

            java.io.File meta = new java.io.File(source.file().getParent(), basename + ".xml");
            CommitType commit = null;
            if (meta.exists())
                commit = MiniJAXB.unmarshal(meta, CommitType.class);

            this.message =
                  commit != null && commit.getMessage() != null
                ? commit.getMessage()
                : p2 != null || p1 != null
                ? basename
                : null;
            this.author =
                  commit != null
                ? commit.getAuthor()
                : null;

            this.tags = new ArrayList<>();
            this.parents = new ArrayList<>();

            if (commit != null) {
                for (TagType tag : commit.getTags())
                    this.tags.add(tag);
                for (ParentType parent : commit.getParents())
                    this.parents.add(parent.getId());
            }
        }

        private final ContentType defaultContentType() {
            switch (defaultIfNull(configuration.settings().getMigrationDefaultContentType(), MigrationDefaultContentType.INCREMENT)) {
                case INCREMENT:
                    return INCREMENT;
                case SCRIPT:
                    return SCRIPT;
                default:
                    throw new UnsupportedOperationException("Unsupported ContentType: " + configuration.settings().getMigrationDefaultContentType());
            }
        }

        @Override
        public String toString() {
            List<String> strings = new ArrayList<>();

            if (id != null)
                strings.add("id: " + id);
            if (message != null)
                strings.add("message: " + message);
            if (!tags.isEmpty())
                strings.add("tags: " + tags);
            if (!parents.isEmpty())
                strings.add("parents: " + parents);

            return "File: " + source.file() + " " + strings;
        }
    }

    /**
     * [#20829] The file layouts supported by {@link #load(java.io.File)}.
     */
    static final String SUPPORTED_LAYOUTS =
        """
        Supported file layouts relative to the migrations directory are:
        - <id>.sql
        - <id>/<file>.sql
        - <id>/<type>/<file>.sql, where <type> is one of: schemas, scripts, increments, decrements, snapshots
        """;

    static final ContentType contentType(java.io.File file, String name) {
        switch (name.toLowerCase()) {
            case "schemas": return ContentType.SCHEMA;
            case "scripts": return ContentType.SCRIPT;
            case "increments": return ContentType.INCREMENT;
            case "snapshots": return ContentType.SNAPSHOT;

            // [#20813] Decrements were not supported in file based migrations
            case "decrements": return ContentType.DECREMENT;
            default:
                throw new DataMigrationVerificationException(
                    "Unsupported content type directory \"" + name + "\" in migration file: " + file.getPath() + "\n" + SUPPORTED_LAYOUTS
                );
        }
    }

    @Override
    public final Commits load(java.io.File directory) throws IOException {
        if (log.isDebugEnabled())
            log.debug("Reading directory", directory);

        // [#20829] A wrong path would otherwise silently produce an empty graph,
        //          whose latest commit is the root commit
        if (!directory.exists())
            throw new DataMigrationVerificationException("Migrations directory does not exist: " + directory.getAbsolutePath());
        else if (!directory.isDirectory())
            throw new DataMigrationVerificationException("Migrations directory is not a directory: " + directory.getAbsolutePath());

        FilePattern sqlPattern = new FilePattern().basedir(directory).pattern("**.sql");
        FilePattern xmlPattern = new FilePattern().basedir(directory).pattern("**.xml");
        List<Source> sql, xml;

        // [#20830] Listener scripts aren't part of any commit
        sql = loadListenerScripts(sqlPattern, sqlPattern.collect());
        xml = xmlPattern.collect().stream().filter(s -> !isListenerScript(xmlPattern, s)).collect(toList());

        if (!isEmpty(sql))
            return loadSQL(sqlPattern, sql);
        else if (!isEmpty(xml))
            return loadXML(xmlPattern, xml);

        // [#20829] An empty directory may be legitimate (e.g. a new project), but it's worth a warning
        log.warn("Migrations directory contains no *.sql or *.xml files: " + directory.getAbsolutePath());
        return this;
    }

    /**
     * [#20830] The directory containing {@link org.jooq.MigrationListener}
     * scripts within a migration directory.
     */
    static final String       LISTENERS       = "listeners";

    /**
     * [#20830] The {@link org.jooq.MigrationListener} events that support
     * listener scripts.
     */
    static final List<String> LISTENER_EVENTS = asList(
        "migrationStart",
        "migrationEnd",
        "migrationFailure",
        "queriesStart",
        "queriesEnd",
        "queryStart",
        "queryEnd"
    );

    private static final boolean isListenerScript(FilePattern pattern, Source source) {
        String path = source.file() == null ? null : pattern.path(source.file());
        return path != null && path.startsWith(LISTENERS + "/");
    }

    /**
     * [#20830] Collect the listener scripts from a migration directory,
     * which are expected at <code>listeners/[event]/[name].sql</code>, and
     * return the remaining sources.
     */
    private final List<Source> loadListenerScripts(FilePattern pattern, List<Source> sources) {
        List<Source> result = new ArrayList<>();

        for (Source source : sources) {
            if (!isListenerScript(pattern, source)) {
                result.add(source);
                continue;
            }

            String path = pattern.path(source.file());
            String[] segments = path.split("/");

            if (segments.length != 3 || !LISTENER_EVENTS.contains(segments[1]))
                throw new DataMigrationVerificationException(
                    """
                    Unsupported listener script: {path}
                    Listener scripts must be located at {listeners}/[event]/[name].sql, where [event] is one of:
                    {events}
                    """.replace("{path}", path)
                       .replace("{listeners}", LISTENERS)
                       .replace("{events}", String.join(", ", LISTENER_EVENTS))
                );

            addListenerScript(segments[1], path, source.readString());
        }

        return result;
    }

    /**
     * [#20830] Add a listener script for an event. A script with the same
     * path replaces an existing script of that event, and the scripts of an
     * event are executed in path order.
     */
    private final void addListenerScript(String event, String path, String content) {
        if (!LISTENER_EVENTS.contains(event))
            throw new DataMigrationVerificationException(
                """
                Unsupported listener script event: {event} for listener script {path}
                Supported events are:
                {events}
                """.replace("{event}", String.valueOf(event))
                   .replace("{path}", String.valueOf(path))
                   .replace("{events}", String.join(", ", LISTENER_EVENTS))
            );
        else if (path == null)
            throw new DataMigrationVerificationException("Listener script for event " + event + " has no path");

        List<File> scripts = listenerScripts.computeIfAbsent(event, e -> new ArrayList<>());
        scripts.removeIf(f -> f.path().equals(path));
        scripts.add(migrations.file(path, content == null ? "" : content, SCRIPT));
        scripts.sort(comparing(File::path));
    }

    private final Commits loadSQL(FilePattern pattern, List<Source> files) throws IOException {

        // [#9506] TODO: Turning a directory into a MigrationsType (and various other conversion)
        //               could be made reusable. This is certainly very useful for testing and interop,
        //               e.g. also to support other formats (Flyway, Liquibase) as source
        TreeMap<String, CommitType> idToCommit = new TreeMap<>(comparing(
            java.io.File::new,
            pattern.fileComparator()
        ));

        List<FileData> list = files.stream().map(s -> new FileData(pattern, s)).collect(toList());

        if (log.isDebugEnabled())
            list.forEach(f -> log.debug("Reading file", f));

        for (FileData f : list)
            idToCommit.putIfAbsent(f.id, new CommitType()
                .withId(f.id)
                .withAuthor(f.author)
                .withMessage(f.message)
                .withTags(f.tags)
            );

        for (FileData f : list) {
            CommitType commit = idToCommit.get(f.id);

            // Parents are implicit
            // [#9506] TODO: What cases of implicit parents are possible. What edge cases aren't?
            if (f.parents.isEmpty()) {
                Entry<String, CommitType> e = idToCommit.lowerEntry(f.id);

                if (e != null)
                    commit.setParents(asList(new ParentType().withId(e.getKey())));
            }

            // Parents are explicit
            else {
                for (String parent : f.parents)
                    if (idToCommit.containsKey(parent))
                        commit.getParents().add(new ParentType().withId(parent));
                    else
                        throw new DataMigrationVerificationException("Parent " + parent + " is not defined");
            }

            commit.getFiles().add(new FileType()
                .withPath(f.path)
                .withContentType(f.contentType)
                .withContent(f.source.readString())
                .withChange(ChangeType.MODIFY)
            );
        }

        if (log.isDebugEnabled())
            log.debug("Loading files into: " + new MigrationsType().withCommits(idToCommit.values()));

        return load(new MigrationsType().withCommits(idToCommit.values()));
    }

    private final Commits loadXML(FilePattern pattern, List<Source> files) throws IOException {
        MigrationsType m = new MigrationsType();

        for (Source s : files) {
            try (Reader reader = s.reader()) {
                // [#20813] Use the reader that is closed by the try-with-resources block
                MigrationsType u = MiniJAXB.unmarshal(reader, MigrationsType.class);
                m = MiniJAXB.append(m, u);
            }
        }

        return load(m);
    }

    @Override
    public final Commits load(MigrationsType migrations) {
        Map<String, CommitType> map = new HashMap<>();

        for (CommitType commit : migrations.getCommits())
            map.put(commit.getId(), commit);

        map.putIfAbsent(Commit.ROOT, new CommitType().withId(root.id()).withMessage(root.message()));
        for (CommitType commit : migrations.getCommits())
            load(map, commit);

        // [#20830] Listener scripts aren't part of any commit
        for (ListenerType listener : migrations.getListeners())
            addListenerScript(listener.getEvent(), listener.getPath(), listener.getContent());

        return this;
    }

    private final Commit load(Map<String, CommitType> map, CommitType commit) {
        Commit result = commitsById.get(commit.getId());

        if (result != null) {
            if (result.equals(root)) {
                ((CommitImpl) result).delta.putAll(CommitImpl.map(files(commit), false));
                ((CommitImpl) result).files = null;
                ((CommitImpl) result).tags.addAll(map(commit.getTags(), t -> new TagImpl(t.getId(), t.getMessage())));
            }

            return result;
        }

        Commit p1 = root;
        Commit p2 = null;

        List<ParentType> parents = commit.getParents();
        int size = parents.size();
        if (size > 0) {
            CommitType c1 = map.get(parents.get(0).getId());

            if (c1 == null)
                throw new DataMigrationVerificationException("Parent not found: " + parents.get(0).getId());

            p1 = load(map, c1);
            if (size == 2) {
                CommitType c2 = map.get(parents.get(1).getId());

                if (c2 == null)
                    throw new DataMigrationVerificationException("Parent not found: " + parents.get(1).getId());

                p2 = load(map, c2);
            }
            else if (size > 2)
                throw new DataMigrationVerificationException("Merging more than two parents not yet supported");
        }

        result = p2 == null
            ? p1.commit(commit.getId(), commit.getMessage(), commit.getAuthor(), files(commit))
            : p1.merge(commit.getId(), commit.getMessage(), commit.getAuthor(), p2, files(commit));

        for (TagType tag : commit.getTags())
            result = result.tag(tag.getId(), tag.getMessage());

        add(result);
        return result;
    }

    private final List<File> files(CommitType commit) {
        return map(commit.getFiles(), f -> migrations.file(f.getPath(), f.getChange() == ChangeType.DELETE ? null : f.getContent(), f.getContentType()));
    }

    @Override
    public final Commits generateIncrements() {
        Commits result = migrations.commits();
        CommitImpl resultRoot = (CommitImpl) result.root();

        // No increments are generated for the root commit, but its contents are retained
        resultRoot.delta.putAll(((CommitImpl) root).delta);
        resultRoot.files = null;
        resultRoot.tags.addAll(root.tags());

        Map<String, Commit> generatedCommits = new HashMap<>();
        generatedCommits.put(root.id(), resultRoot);

        for (Commit commit : this)
            generateIncrements(result, generatedCommits, commit);

        return result;
    }

    private final Commit generateIncrements(Commits result, Map<String, Commit> generatedCommits, Commit commit) {
        Commit r = generatedCommits.get(commit.id());

        if (r != null)
            return r;

        List<Commit> parents = commit.parents();
        List<File> delta = new ArrayList<>(commit.delta());
        List<GeneratedQuery> generated = ((CommitImpl) commit).generatedQueries();

        if (!generated.isEmpty()) {
            String path = commit.id() + "-generated-increment.sql";

            if (anyMatch(delta, f -> path.equals(f.path())))
                throw new DataMigrationVerificationException(
                    """
                    Cannot generate increment {path} for commit {commit}, as the commit already contains a file of the same name.
                    This may happen if the SCHEMA files of a commit whose increments have been generated before still produce a diff:
                    {queries}
                    """.replace("{commit}", commit.id())
                       .replace("{path}", path)
                       .replace("{queries}", "" + configuration.dsl().queries(map(generated, GeneratedQuery::query)))
                );

            delta.add(migrations.file(path, MigrationConflicts.increment(renderContext(), commit.id(), generated), INCREMENT));

            if (log.isDebugEnabled())
                log.debug("Generating increment", path + " for commit " + commit.id());
        }

        Commit p1 = generateIncrements(result, generatedCommits, parents.get(0));

        if (parents.size() == 1)
            r = p1.commit(commit.id(), commit.message(), commit.author(), delta);
        else if (parents.size() == 2)
            r = p1.merge(commit.id(), commit.message(), commit.author(), generateIncrements(result, generatedCommits, parents.get(1)), delta);
        else
            throw new DataMigrationVerificationException("Merging more than two parents not yet supported");

        for (Tag tag : commit.tags())
            r = r.tag(tag.id(), tag.message());

        r = r.valid(commit.valid());
        result.add(r);
        generatedCommits.put(r.id(), r);
        return r;
    }

    private final org.jooq.DSLContext renderContext() {
        return configuration.derive(SettingsTools.clone(configuration.settings()).withRenderFormatted(true)).dsl();
    }

    @Override
    public final MigrationsType export() {

        // [#20813] Export the root commit only if it has any content
        return new MigrationsType().withCommits(map(filter(this, c -> !Commit.ROOT.equals(c.id()) || !c.delta().isEmpty() || !c.tags().isEmpty()), commit -> new CommitType()
            .withId(commit.id())
            .withMessage(commit.message())
            .withAuthor(commit.author())
            .withParents(map(commit.parents(), parent -> new ParentType().withId(parent.id())))
            .withTags(map(commit.tags(), tag -> new TagType().withId(tag.id()).withMessage(tag.message())))
            // [#20813] Export the changes of each commit, including deletions, not the full file state
            .withFiles(map(commit.delta(), file -> new FileType()
                .withPath(file.path())
                .withContent(file.content())
                .withContentType(file.type())
                .withChange(file.content() == null ? ChangeType.DELETE : ChangeType.MODIFY)
            ))
        ))

        // [#20830] Export listener scripts in event and path order
        .withListeners(listenerScripts.entrySet()
            .stream()
            .sorted(Entry.comparingByKey(comparing(LISTENER_EVENTS::indexOf)))
            .flatMap(e -> e.getValue().stream().map(f -> new ListenerType()
                .withEvent(e.getKey())
                .withPath(f.path())
                .withContent(f.content())
            ))
            .collect(toList())
        );
    }

    @Override
    public String toString() {
        return "" + commitsById.values();
    }
}
