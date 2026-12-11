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

import java.util.List;

import org.jooq.Binding;
import org.jooq.Catalog;
import org.jooq.Check;
import org.jooq.Comment;
import org.jooq.Configuration;
import org.jooq.Context;
import org.jooq.Converter;
import org.jooq.DataType;
import org.jooq.Domain;
import org.jooq.Field;
import org.jooq.Function1;
import org.jooq.Function2;
import org.jooq.Name;
import org.jooq.Schema;
import org.jooq.ContextConverter;
import org.jooq.QueryPart;
import org.jooq.impl.QOM.UNotYetImplemented;

import org.jetbrains.annotations.NotNull;

/**
 * @author Lukas Eder
 */
class DomainImpl<T>
extends
    AbstractNamed
implements
    Domain<T>,
    UNotYetImplemented
{

    private final Schema      schema;
    private final Check<?>[]  checks;
    private final DataType<T> type;

    DomainImpl(Schema schema, Name name, Comment comment, DataType<T> type, Check<?>... checks) {
        super(qualify(schema, name), comment);

        this.schema = schema;
        this.checks = checks;
        this.type = new DomainDataType<>(this, type);
    }

    @Override
    public final Catalog getCatalog() {
        return getSchema() == null ? null : getSchema().getCatalog();
    }

    @Override
    public final Schema getSchema() {
        return schema;
    }

    @Override
    public final List<Check<?>> getChecks() {
        return unmodifiableList(asList(checks));
    }

    @Override
    public final ContextConverter<?, T> getConverter() {
        return type.getConverter();
    }

    @Override
    public final Binding<?, T> getBinding() {
        return type.getBinding();
    }

    @Override
    public final Class<T> getType() {
        return type.getType();
    }

    @Override
    public final DataType<T> getDataType() {
        return type;
    }

    @Override
    public final DataType<T> getDataType(Configuration configuration) {
        return type.getDataType(configuration);
    }

    @Override
    public final void accept(Context<?> ctx) {

        // [#9446] Apply schema mapping to the object's schema
        QualifiedImpl.acceptMappedSchemaQualifiedName(ctx, getSchema(), getQualifiedName());
    }

    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final DataType<T> $dataType() {
        return type;
    }

    @Override
    public final Schema $schema() {
        return getSchema();
    }
}
