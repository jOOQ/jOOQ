package org.jooq.codegen;

import static java.lang.Boolean.TRUE;
import static java.util.stream.Collectors.toList;
import static org.jooq.codegen.GenerationUtil.PLAIN_GENERIC_TYPE_PATTERN;
import static org.jooq.codegen.GenerationUtil.TYPE_REFERENCE_PATTERN;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jooq.codegen.GeneratorStrategy.Mode;
import org.jooq.meta.Definition;
import org.jooq.meta.jaxb.CommentType;
import org.jooq.meta.jaxb.GeneratedSerialVersionUID;
import org.jooq.tools.StringUtils;

/**
 * A wrapper for a {@link PrintWriter}
 * <p>
 * This wrapper adds Java printing features to the general
 * {@link GeneratorWriter}
 *
 * @author Lukas Eder
 */
public class JavaWriter extends GeneratorWriter<JavaWriter> {

    private static final String             SERIAL_STATEMENT = "__SERIAL_STATEMENT__";
    private static final String             IMPORT_STATEMENT = "__IMPORT_STATEMENT__";

    private Set<String>                     fullyQualifiedTypesPatterns;
    private String                          fullyQualifiedTypes;
    private Pattern                         fullyQualifiedTypesPattern;
    private final boolean                   javadoc;
    private final Set<String>               refConflicts;
    private final Set<String>               samePackageTypes;
    private final Set<String>               qualifiedTypes   = new TreeSet<>(qualifiedTypeComparator());
    private final Map<String, String>       unqualifiedTypes = new TreeMap<>();
    private final Map<String, String>       implicitTypes    = new TreeMap<>();
    private final String                    className;
    private String                          packageName;
    private final boolean                   isJava;
    private final boolean                   isScala;
    private final boolean                   isKotlin;
    private final GeneratedSerialVersionUID generatedSerialVersionUID;
    private final Mode                      mode;
    private boolean                         ignoreImports;

    public JavaWriter(File file, String fullyQualifiedTypes) {
        this(file, fullyQualifiedTypes, null);
    }

    public JavaWriter(File file, String fullyQualifiedTypes, String encoding) {
        this(file, fullyQualifiedTypes, encoding, true);
    }

    public JavaWriter(File file, String fullyQualifiedTypes, String encoding, boolean javadoc) {
        this(file, fullyQualifiedTypes, encoding, javadoc, null);
    }

    public JavaWriter(File file, String fullyQualifiedTypes, String encoding, boolean javadoc, Files files) {
        this(file, fullyQualifiedTypes, encoding, javadoc, files, GeneratedSerialVersionUID.CONSTANT);
    }

    public JavaWriter(File file, String fullyQualifiedTypes, String encoding, boolean javadoc, Files files, GeneratedSerialVersionUID generatedSerialVersionUID) {
        this(file, fullyQualifiedTypes, encoding, javadoc, files, generatedSerialVersionUID, null);
    }

    public JavaWriter(File file, String fullyQualifiedTypes, String encoding, boolean javadoc, Files files, GeneratedSerialVersionUID generatedSerialVersionUID, Mode mode) {
        super(file, encoding, files);

        this.className = file.getName().replaceAll("\\.(java|scala|kt)$", "");
        this.isJava = file.getName().endsWith(".java");
        this.isScala = file.getName().endsWith(".scala");
        this.isKotlin = file.getName().endsWith(".kt");
        this.refConflicts = new HashSet<>();
        this.samePackageTypes = new HashSet<>();
        this.fullyQualifiedTypes = fullyQualifiedTypes;
        this.fullyQualifiedTypesPattern = fullyQualifiedTypesPattern();
        this.fullyQualifiedTypesPatterns = new HashSet<>();
        this.fullyQualifiedTypesPatterns.add(fullyQualifiedTypes);
        this.javadoc = javadoc;
        this.generatedSerialVersionUID = generatedSerialVersionUID;
        this.mode = mode;

        if (isJava || isKotlin)
            tabString("    ");
        else if (isScala)
            tabString("  ");
    }

    public JavaWriter addFullyQualifiedTypes(String moreTypes) {
        if (fullyQualifiedTypesPatterns.add(moreTypes)) {
            fullyQualifiedTypes = fullyQualifiedTypes + "|" + moreTypes;
            fullyQualifiedTypesPattern = fullyQualifiedTypesPattern();
        }

        return this;
    }

    private Pattern fullyQualifiedTypesPattern() {
        return fullyQualifiedTypes == null ? null : Pattern.compile(fullyQualifiedTypes);
    }

    public JavaWriter print(Class<?> clazz) {
        printClass(clazz.getCanonicalName());
        return this;
    }

    public JavaWriter printClass(String clazz) {
        print(ref(clazz));
        return this;
    }

    public JavaWriter javadocAndAnnotations(Definition definition, String string, Object... args) {
        javadoc(string, args);
        annotations(definition);

        return this;
    }

    public JavaWriter annotations(Definition definition) {










        return this;
    }

    public JavaWriter javadoc(String string, Object... args) {
        println();

        if (javadoc) {

            // [#3450] [#4575] [#7693] Must not print */ inside Javadoc
            String escaped = escapeJavadoc(string);
            Object[] escapedArgs = Arrays.copyOf(args, args.length);
            for (int i = 0; i < escapedArgs.length; i++)

                // [#17938] String arguments are identifiers (e.g. object names),
                //          which must be HTML escaped. Comments are passed as
                //          already escaped List arguments, and are not escaped
                //          again here.
                escapedArgs[i] = escapeJavadoc(escapedArgs[i] instanceof String s ? escapeEntities(s) : escapedArgs[i]);

            println("/**");
            println(escaped, escapedArgs);
            println(" */");
        }

        return this;
    }

    @SuppressWarnings("unchecked")
    static Object escapeJavadoc(Object object) {
        if (object instanceof String)
            return escapeJavadoc((String) object);
        else if (object instanceof List)
            return ((List<Object>) object).stream().map(JavaWriter::escapeJavadoc).collect(toList());
        else
            return object;
    }

    static String escapeEntities(String string) {
        if (string == null)
            return null;

        // [#5704] [#17938] Do not allow certain HTML entities
        return string
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;");
    }

    static String escapeJavadoc(String string) {

        // [#3450] [#4880] [#7693] Must not print */ inside Javadoc
        return string
            .replace("/*", "/ *")
            .replace("*/", "* /")

            // [#21124] Java translates Unicode escapes prior to recognising comments, so
            //          they could terminate the Javadoc, or be malformed (e.g. C:\\users)
            .replace("\\u", "&#92;u");
    }

    public Mode mode() {
        return mode;
    }

    public JavaWriter header(String header, Object... args) {
        println();
        println("// -------------------------------------------------------------------------");
        println("// " + header, args);
        println("// -------------------------------------------------------------------------");

        return this;
    }

    public JavaWriter override() {
        println("@%s", Override.class);
        return this;
    }

    public JavaWriter overrideIf(boolean override) {
        if (override)
            println("@%s", Override.class);

        return this;
    }

    public JavaWriter overrideInherit() {
        println();
        override();
        return this;
    }

    public JavaWriter overrideInheritIf(boolean override) {
        println();
        if (override)
            override();

        return this;
    }

    public void printSerial() {
        if (isJava && generatedSerialVersionUID != GeneratedSerialVersionUID.OFF) {
            println();
            println("private static final long serialVersionUID = %s;", SERIAL_STATEMENT);
        }
    }

    @SuppressWarnings("hiding")
    public void printPackageSpecification(String packageName) {
        this.packageName = packageName;

        if (isScala || isKotlin)
            println("package %s", packageName);
        else
            println("package %s;", packageName);
    }

    public void printImports() {
        println(IMPORT_STATEMENT);
    }

    /**
     * Subclasses may override this to specify their own order of qualified types.
     */
    protected Comparator<String> qualifiedTypeComparator() {
        return null;
    }

    @Override
    protected String beforeClose(String string) {
        string = super.beforeClose(string);
        StringBuilder importString = new StringBuilder();
        Pattern samePackagePattern = Pattern.compile(packageName + "\\.[^.]+");
        String dotClassName = "." + className;

        String previous = "";
        for (String imp : qualifiedTypes) {

            // [#4021] For Scala interoperability, we better also import
            // java.lang types
            if ((isJava || isKotlin) && imp.startsWith("java.lang."))
                continue;

            // [#6248] java.lang.Integer is converted to kotlin.Int, and shouldn't be imported
            if (isKotlin && imp.startsWith("kotlin.") && !imp.substring("kotlin.".length()).contains("."))
                continue;

            // [#4457] kotlin.jvm types (e.g. JvmName) are implicitly imported, too
            if (isKotlin && imp.startsWith("kotlin.jvm.") && !imp.substring("kotlin.jvm.".length()).contains("."))
                continue;

            // Don't import the class itself
            if (imp.endsWith(dotClassName))
                continue;

            // [#4229] [#4531] [#11103] Avoid warnings due to unnecessary same-package imports
            if (packageName != null && packageName.length() > 0 && samePackagePattern.matcher(imp).matches())
                continue;

            String topLevelPackage = imp.split("\\.")[0];

            if (!topLevelPackage.equals(previous))
                importString.append(newlineString());

            importString.append("import ")
                        .append(imp)
                        .append(isScala || isKotlin ? "" : ";").append(newlineString());

            previous = topLevelPackage;
        }

        string = string.replaceAll(IMPORT_STATEMENT, Matcher.quoteReplacement(importString.toString()));

        if (isJava) {
            switch (StringUtils.defaultIfNull(generatedSerialVersionUID, GeneratedSerialVersionUID.CONSTANT)) {
                case HASH:
                    string = string.replaceAll(SERIAL_STATEMENT, Matcher.quoteReplacement(String.valueOf(string.hashCode())));
                    break;

                case OFF:
                    break;

                case CONSTANT:
                default:
                    string = string.replaceAll(SERIAL_STATEMENT, Matcher.quoteReplacement("1L"));
                    break;
            }
        }

        return string;
    }

    public JavaWriter refConflicts(List<String> conflicts) {
        this.refConflicts.addAll(conflicts);
        return this;
    }

    /**
     * [#4457] Register the simple names of other types that are generated into
     * the same package as this writer's type.
     * <p>
     * In Java and Kotlin, a type from the same package shadows a
     * <code>java.lang</code> type of the same simple name (e.g. a generated
     * <code>Class</code> table shadows {@link java.lang.Class}), so references
     * to such <code>java.lang</code> types must remain fully qualified.
     */
    public JavaWriter samePackageTypes(Collection<String> types) {
        this.samePackageTypes.addAll(types);
        return this;
    }

    /**
     * [#4457] Reference a type that the language makes available implicitly
     * (e.g. <code>scala.Unit</code>), without adding an import for it.
     * <p>
     * The simple name is returned, unless it is shadowed by a type of the same
     * name in the same package, by this writer's own type, or by another
     * (non built-in) type of the same name that this writer already
     * references, e.g. through an import. In those cases, the fully qualified
     * name is returned. The simple name is registered, so that subsequent
     * references to other (non built-in) types of the same name remain
     * qualified.
     * <p>
     * Other built-in types of the same name (e.g. <code>java.lang.Long</code>
     * vs. <code>scala.Long</code>) don't count as shadowing, to keep the
     * simple names as they've always been generated.
     */
    public String refImplicit(String qualifiedType) {
        String unqualifiedType = qualifiedType.substring(qualifiedType.lastIndexOf('.') + 1);
        String existing = unqualifiedTypes.get(unqualifiedType);

        if (samePackageTypes.contains(unqualifiedType)
                || className.equals(unqualifiedType)
                || (existing != null && !existing.equals(qualifiedType) && !builtIn(existing)))
            return qualifiedType;

        implicitTypes.putIfAbsent(unqualifiedType, qualifiedType);
        return unqualifiedType;
    }

    @Override
    protected List<String> ref(List<String> clazz, int keepSegments) {
        if (ignoreImports)
            return super.ref(clazz, keepSegments);

        List<String> result = new ArrayList<>(clazz == null ? 0 : clazz.size());

        if (clazz != null) {
            for (String c : clazz) {

                // Skip unqualified and primitive types
                checks: {
                    if (!c.contains("."))
                        break checks;

                    c = patchKotlinClasses(c);

                    // com.example.Table.TABLE.COLUMN (with keepSegments = 3)
                    if (fullyQualifiedTypesPattern != null && fullyQualifiedTypesPattern.matcher(c).matches())
                        break checks;

                    Matcher m = TYPE_REFERENCE_PATTERN.matcher(c);
                    if (!m.find())
                        break checks;

                    // [com, example, Table, TABLE, COLUMN]
                    List<String> split = Arrays.asList(m.group(1).split("\\."));

                    // com.example.Table
                    String qualifiedType = StringUtils.join(split.subList(0, split.size() - keepSegments + 1).toArray(), ".");

                    // Table
                    String unqualifiedType = split.get(split.size() - keepSegments);

                    // Table.TABLE.COLUMN
                    String remainder = StringUtils.join(split.subList(split.size() - keepSegments, split.size()).toArray(), ".");

                    // [#9697] Don't import a class from a different package by the same name as this class
                    if ((className.equals(unqualifiedType) && (packageName == null || !qualifiedType.equals(packageName + "." + className)))
                        || (unqualifiedTypes.containsKey(unqualifiedType) && !qualifiedType.equals(unqualifiedTypes.get(unqualifiedType))))
                        break checks;

                    // [#10561] Don't import type that conflicts with a local identifier
                    if (refConflicts.contains(unqualifiedType))
                        break checks;

                    // [#4457] Don't import a type that would shadow an implicitly referenced type
                    if (implicitTypes.containsKey(unqualifiedType)
                            && !qualifiedType.equals(implicitTypes.get(unqualifiedType))
                            && !builtIn(qualifiedType))
                        break checks;

                    // [#4457] Implicitly imported types (e.g. java.lang.Class, or kotlin.String)
                    //         are shadowed by types of the same name in the same package
                    if (samePackageTypes.contains(unqualifiedType)
                            && qualifiedType.equals(packageOf(qualifiedType) + "." + unqualifiedType)
                            && implicitlyImported(packageOf(qualifiedType)))
                        break checks;

                    // [#10561] Don't import a class that conflicts with a local identifier
                    // [#20062] Don't import nested classes in parent class
                    if (isScala || !c.startsWith(packageName + "." + className + ".")) {
                        unqualifiedTypes.put(unqualifiedType, qualifiedType);
                        qualifiedTypes.add(qualifiedType);
                    }

                    String generic = m.group(2);

                    // Consider importing generic type arguments, recursively
                    c = remainder
                      + (PLAIN_GENERIC_TYPE_PATTERN.matcher(generic).matches()
                      ?  generic.substring(0, 1) + ref(generic.substring(1, generic.length() - 1)) + generic.substring(generic.length() - 1)
                      :  generic);
                }

                // If any of the above tests fail, c will remain the unchanged,
                // fully qualified type name.
                result.add(c);
            }
        }

        return result;
    }

    private static boolean builtIn(String qualifiedType) {
        String pkg = packageOf(qualifiedType);
        return "java.lang".equals(pkg) || "scala".equals(pkg) || "kotlin".equals(pkg);
    }

    private static String packageOf(String qualifiedType) {
        int i = qualifiedType.lastIndexOf('.');
        return i < 0 ? "" : qualifiedType.substring(0, i);
    }

    /**
     * [#4457] Packages whose types are imported implicitly by the language,
     * and are thus shadowed by types of the same name in the current package.
     */
    private boolean implicitlyImported(String pkg) {
        if (isJava)
            return "java.lang".equals(pkg);
        else if (isKotlin)
            return KOTLIN_DEFAULT_IMPORTS.contains(pkg);
        else
            return false;
    }

    private static final Set<String> KOTLIN_DEFAULT_IMPORTS = new HashSet<>(Arrays.asList(
        "java.lang",
        "kotlin",
        "kotlin.annotation",
        "kotlin.collections",
        "kotlin.comparisons",
        "kotlin.io",
        "kotlin.jvm",
        "kotlin.ranges",
        "kotlin.sequences",
        "kotlin.text"
    ));

    private static final Pattern KOTLIN_ARRAY_PATTERN = Pattern.compile("kotlin.Array<(.*)\\?>");

    private String patchKotlinClasses(String c) {
        // [#10768] TODO: Is this the right place to patch these classes?

        Matcher m;
        if (isKotlin) {
            if (c.endsWith("[]"))
                c = "kotlin.Array<" + patchKotlinClasses(c.substring(0, c.length() - 2)) + "?>";
            else if (Byte.class.getName().equals(c))
                c = "kotlin.Byte";
            else if (Short.class.getName().equals(c))
                c = "kotlin.Short";
            else if (Integer.class.getName().equals(c))
                c = "kotlin.Int";
            else if (Long.class.getName().equals(c))
                c = "kotlin.Long";
            else if (Float.class.getName().equals(c))
                c = "kotlin.Float";
            else if (Double.class.getName().equals(c))
                c = "kotlin.Double";
            else if (Boolean.class.getName().equals(c))
                c = "kotlin.Boolean";
            else if (Character.class.getName().equals(c))
                c = "kotlin.Char";
            else if (String.class.getName().equals(c))
                c = "kotlin.String";
            else if (Object.class.getName().equals(c))
                c = "kotlin.Any";
            else if ((m = KOTLIN_ARRAY_PATTERN.matcher(c)).matches())
                c = m.replaceAll("kotlin.Array<" + ref(patchKotlinClasses(m.group(1))) + "?>");
        }

        return c;
    }

    public void ignoreImports(boolean ignoreImports) {
        this.ignoreImports = ignoreImports;
    }
}
