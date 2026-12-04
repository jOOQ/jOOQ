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

import java.util.List;

import org.jooq.Binding;
import org.jooq.CharacterSet;
import org.jooq.Collation;
import org.jooq.Configuration;
import org.jooq.ContextConverter;
import org.jooq.Converter;
import org.jooq.ConverterContext;
import org.jooq.DataType;
import org.jooq.EnumType;
import org.jooq.Field;
import org.jooq.Generator;
import org.jooq.Nullability;
import org.jooq.impl.QOM.GenerationLocation;
import org.jooq.impl.QOM.GenerationMode;
import org.jooq.impl.QOM.GenerationOption;
import org.jooq.impl.QOM.LengthUnit;

/**
 * @author Lukas Eder
 * @deprecated - 3.14.0 - [#9492] [#10312] - A compatibility implementation for
 *             converted data types, which registers itself in the static type
 *             registry for legacy reasons.
 */
@Deprecated
final class LegacyConvertedDataType<T, U> extends DefaultDataType<U> {

    private final AbstractDataTypeX<T> delegate;

    @Deprecated
    @SuppressWarnings("unchecked")
    LegacyConvertedDataType(AbstractDataTypeX<T> delegate, Binding<? super T, U> binding) {
        super(
            null,
            binding.converter().toType(),
            binding,
            delegate.getQualifiedName(),
            delegate.getTypeName(),
            delegate.getCastTypeName(),
            delegate.getDDLTypeName(),
            delegate.precisionDefined() ? delegate.precision() : null,
            delegate.scaleDefined() ? delegate.scale() : null,
            delegate.lengthDefined() ? delegate.length() : null,
            delegate.lengthDefined() ? delegate.lengthUnit() : null,
            delegate.nullability(),
            (Field<U>) delegate.defaultValue()
        );

        this.delegate = delegate;
    }

    @Deprecated
    @SuppressWarnings("unchecked")
    @Override
    DefaultDataType<U> construct(
        Integer newPrecision,
        Integer newScale,
        Integer newLength,
        LengthUnit newLengthUnit,
        Nullability newNullability,
        boolean newHidden,
        boolean newRedacted,
        boolean newReadonly,
        Generator<?, ?, U> newGeneratedAlwaysAs,
        GenerationOption newGenerationOption,
        GenerationLocation newGenerationLocation,
        Collation newCollation,
        CharacterSet newCharacterSet,
        GenerationMode newIdentity,
        Field<U> newDefaultValue
    ) {
        return new LegacyConvertedDataType<>(
            ((AbstractDataTypeX) delegate).construct(
                newPrecision,
                newScale,
                newLength,
                newLengthUnit,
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
                newDefaultValue
            ),
            (Binding<T, U>) getBinding()
        );
    }

    @Deprecated
    @Override
    public int getSQLType() {
        return delegate.getSQLType();
    }

    @Deprecated
    @Override
    public String getTypeName(Configuration configuration) {
        return delegate.getTypeName(configuration);
    }

    @Deprecated
    @Override
    public String getCastTypeName(Configuration configuration) {
        return delegate.getCastTypeName(configuration);
    }

    @Deprecated
    @Override
    public String getDDLTypeName(Configuration configuration) {
        return delegate.getDDLTypeName(configuration);
    }

    @Deprecated
    @SuppressWarnings("unchecked")
    @Override
    final boolean convertNeedsConverterContext() {
        return !(getConverter() instanceof ContextIndependentConverter)
            || delegate.convertNeedsConverterContext();
    }

    @Override
    final U convert(Object object, ConverterContext cc) {
        if (getConverter().toType().isInstance(object))
            return (U) object;

        // [#3200] Try to convert arbitrary objects to T
        else
            return ((ContextConverter<T, U>) getConverter()).from(delegate.convert(object, cc), cc);
    }

    @Deprecated
    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public <X> DataType<X> asConvertedDataType(Converter<? super U, X> converter) {
        return super.asConvertedDataType(new ChainedConverterBinding(getBinding(), converter));
    }

    @Deprecated
    static final boolean isInstance(DataType<?> t) {
        return t instanceof LegacyConvertedDataType
            || t instanceof ArrayDataType && isInstance(((ArrayDataType<?>) t).getArrayComponentDataType())
            || t instanceof DataTypeProxy && isInstance(((DataTypeProxy<?>) t).type());
    }

    @Override
    public final List<String> getLiteralStrings() {
        return delegate.getLiteralStrings();
    }

    @Override
    public final List<EnumType> getLiterals() {
        return delegate.getLiterals();
    }
}
