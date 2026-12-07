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
import static java.util.Collections.unmodifiableList;
import static org.jooq.impl.CommentImpl.NO_COMMENT;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.jooq.Binding;
import org.jooq.CharacterSet;
import org.jooq.Collation;
import org.jooq.Configuration;
import org.jooq.DataType;
import org.jooq.EnumType;
import org.jooq.Field;
import org.jooq.Generator;
import org.jooq.Name;
import org.jooq.Nullability;
import org.jooq.SQLDialect;
import org.jooq.impl.QOM.GenerationLocation;
import org.jooq.impl.QOM.GenerationMode;
import org.jooq.impl.QOM.GenerationOption;
import org.jooq.impl.QOM.LengthUnit;
import org.jooq.tools.reflect.Reflect;

/**
 * [#9509] A named enum data type that is described by its qualified name and
 * its literals, without being backed by a Java {@link EnumType} class.
 * <p>
 * Such data types are produced e.g. by {@link org.jooq.Meta#getEnums()}. Their
 * {@link #getType()} is {@link EnumType}. An {@link EnumType} class is compiled
 * in memory only if it is needed, e.g. by {@link #getLiterals()}.
 * <p>
 * Unlike {@link DefaultDataType}, this type doesn't register itself in any
 * static type registry, as all instances share the same {@link #getType()}.
 *
 * @author Lukas Eder
 */
final class EnumLiteralsDataType extends AbstractDataTypeX<EnumType> {

    private final List<String>                    literals;
    private final Integer                         length;
    private final Nullability                     nullability;
    private final boolean                         hidden;
    private final boolean                         redacted;
    private final boolean                         readonly;
    private final Generator<?, ?, EnumType>       generatedAlwaysAs;
    private final GenerationOption                generationOption;
    private final GenerationLocation              generationLocation;
    private final Collation                       collation;
    private final CharacterSet                    characterSet;
    private final GenerationMode                  identity;
    private final Field<EnumType>                 defaultValue;
    private final Binding<?, EnumType>            binding;
    private transient Class<? extends EnumType>   enumClass;

    EnumLiteralsDataType(Name name, Collection<String> literals) {
        this(name, unmodifiableList(new ArrayList<>(literals)), null, Nullability.DEFAULT, false, false, false, null, GenerationOption.DEFAULT, GenerationLocation.SERVER, null, null, null, null, null);
    }

    private EnumLiteralsDataType(
        Name name,
        List<String> literals,
        Class<? extends EnumType> enumClass,
        Nullability nullability,
        boolean hidden,
        boolean redacted,
        boolean readonly,
        Generator<?, ?, EnumType> generatedAlwaysAs,
        GenerationOption generationOption,
        GenerationLocation generationLocation,
        Collation collation,
        CharacterSet characterSet,
        GenerationMode identity,
        Field<EnumType> defaultValue,
        Integer length
    ) {
        super(name, NO_COMMENT);

        this.literals = literals == null ? new ArrayList<>() : literals;
        this.enumClass = enumClass;
        this.nullability = DefaultDataType.nullabilityDefault(nullability);
        this.hidden = hidden;
        this.redacted = redacted;
        this.readonly = readonly;
        this.generatedAlwaysAs = generatedAlwaysAs;
        this.generationOption = DefaultDataType.generationOptionDefault(generationOption);
        this.generationLocation = DefaultDataType.generationLocationDefault(generationLocation);
        this.collation = collation;
        this.characterSet = characterSet;
        this.identity = identity;
        this.defaultValue = defaultValue;
        this.length = length;
        this.binding = DefaultBinding.binding(this);
    }

    @Override
    final AbstractDataTypeX<EnumType> construct(
        Integer newPrecision,
        Integer newScale,
        Integer newLength,
        LengthUnit newLengthUnit,
        Nullability newNullability,
        boolean newHidden,
        boolean newRedacted,
        boolean newReadonly,
        Generator<?, ?, EnumType> newGeneratedAlwaysAs,
        GenerationOption newGenerationOption,
        GenerationLocation newGenerationLocation,
        Collation newCollation,
        CharacterSet newCharacterSet,
        GenerationMode newIdentity,
        Field<EnumType> newDefaultValue
    ) {
        return new EnumLiteralsDataType(
            getQualifiedName(),
            literals,
            enumClass,
            newNullability,
            newHidden,
            newRedacted,
            newReadonly,
            newGeneratedAlwaysAs,
            newGenerationOption,
            newGenerationLocation,
            newCollation,
            newCharacterSet,
            newIdentity,
            newDefaultValue,
            newLength
        );
    }

    // -------------------------------------------------------------------------
    // XXX: Enum API
    // -------------------------------------------------------------------------

    @Override
    public final List<String> getLiteralStrings() {
        return literals;
    }

    @Override
    public final List<EnumType> getLiterals() {
        return unmodifiableList(asList((EnumType[]) enumClass().getEnumConstants()));
    }

    /**
     * The {@link EnumType} class representing this enum type, compiled in
     * memory upon first access.
     */
    final Class<? extends EnumType> enumClass() {
        if (enumClass == null)
            enumClass = compile(getQualifiedName(), literals);

        return enumClass;
    }

    /**
     * Compile an in-memory {@link EnumType} class for an enum type.
     * <p>
     * This is used for named enum types without a Java class (e.g. from
     * {@link org.jooq.Meta#getEnums()} or the interpreter), as well as for
     * inline, unnamed enum types, e.g. when parsing MySQL's
     * <code>ENUM('a', 'b')</code> column types.
     *
     * @param name The enum type's qualified name, or an empty name for inline
     *            enum types, whose {@link EnumType#getName()} is
     *            <code>null</code>.
     */
    static final Class<? extends EnumType> compile(Name name, List<String> literals) {
        StringBuilder content = new StringBuilder();

        content.append(
                    "package org.jooq.impl;\n"
                  + "enum $CLASS implements org.jooq.EnumType {\n");

        for (int i = 0; i < literals.size(); i++)
            content.append("  E").append(i).append("(\"").append(javaStringContent(literals.get(i))).append("\"),\n");

        content.append(
                    "  ;\n"
                  + "  final String literal;\n"
                  + "  private $CLASS(String literal) { this.literal = literal; }\n"
                  + "  @Override\n"
                  + "  public String getLiteral() {\n"
                  + "    return literal;\n"
                  + "  }\n"
                  + "  @Override\n"
                  + "  public String getName() {\n"
                  + "    return ").append(name.empty() ? "null" : "\"" + javaStringContent(name.last()) + "\"").append(";\n"
                  + "  }\n"
                  + "  @Override\n"
                  + "  public org.jooq.Schema getSchema() {\n"
                  + "    return ").append(name.empty() || !name.qualified() ? "null" : "org.jooq.impl.DSL.schema(org.jooq.impl.DSL.name(\"" + javaStringContent(name.qualifier().last()) + "\"))").append(";\n"
                  + "  }\n"
                  + "}");

        // Each call compiles a new class (usually in its own class loader). Callers that need the
        // class repeatedly should cache it, as EnumLiteralsDataType.enumClass() does. The class name
        // depends on the content to avoid clashes, should Reflect.compile() find an existing class.
        // The GeneratedEnum prefix is excluded from instrumentation by jOOQ's test agent.
        String className = "GeneratedEnum" + (content.toString().hashCode() & 0x7FFFFFFF);
        return Reflect.compile("org.jooq.impl." + className, content.toString().replace("$CLASS", className)).get();
    }

    private static final String javaStringContent(String string) {
        return string
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r");
    }

    // -------------------------------------------------------------------------
    // XXX: DataType API
    // -------------------------------------------------------------------------

    @Override
    public final DataType<EnumType> getSQLDataType() {
        return this;
    }

    @Override
    public final DataType<EnumType> getDataType(Configuration configuration) {
        return this;
    }

    @Override
    public final Binding<?, EnumType> getBinding() {
        return binding;
    }

    @Override
    public final Class<EnumType> getType() {
        return EnumType.class;
    }

    @Override
    public final SQLDialect getDialect() {
        return null;
    }

    @Override
    public final Nullability nullability() {
        return nullability;
    }

    @Override
    public final boolean hidden() {
        return hidden;
    }

    @Override
    public final boolean redacted() {
        return redacted;
    }

    @Override
    public final boolean readonly() {
        return readonly;
    }

    @Override
    public final Generator<?, ?, EnumType> generatedAlwaysAsGenerator() {
        return generatedAlwaysAs;
    }

    @Override
    public final GenerationOption generationOption() {
        return generationOption;
    }

    @Override
    public final GenerationLocation generationLocation() {
        return generationLocation;
    }

    @Override
    public final Collation collation() {
        return collation;
    }

    @Override
    public final CharacterSet characterSet() {
        return characterSet;
    }

    @Override
    public final boolean identity() {
        return identity != null;
    }

    @Override
    public final GenerationMode identityMode() {
        return identity;
    }

    @Override
    public final Field<EnumType> default_() {
        return defaultValue;
    }

    @Override
    final String typeName0() {
        return getQualifiedName().last();
    }

    @Override
    final String castTypePrefix0() {
        return typeName0();
    }

    @Override
    final String castTypeSuffix0() {
        return "";
    }

    @Override
    final String castTypeName0() {
        return typeName0();
    }

    @Override
    final String ddlTypeName0() {
        return typeName0();
    }

    @Override
    final Class<?> tType0() {
        return EnumType.class;
    }

    @Override
    final Class<EnumType> uType0() {
        return EnumType.class;
    }

    @Override
    final Integer precision0() {
        return null;
    }

    @Override
    final Integer scale0() {
        return null;
    }

    @Override
    final Integer length0() {
        return length;
    }

    @Override
    final LengthUnit lengthUnit0() {
        return LengthUnit.DEFAULT;
    }
}
