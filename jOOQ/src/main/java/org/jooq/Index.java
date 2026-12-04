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

import org.jooq.impl.DSL;
import org.jooq.impl.QOM;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus.Experimental;

/**
 * A DDL index definition.
 * <p>
 * Instances can be created using {@link DSL#index(Name)} and overloads.
 *
 * @author Lukas Eder
 */
public interface Index extends TableElement {

    /**
     * The table on which this index is defined.
     */
    @Nullable
    Table<?> getTable();

    /**
     * The sort field expressions on which this index is defined.
     */
    @NotNull
    List<SortField<?>> getFields();

    /**
     * The non-key fields that are included in this covering index, e.g. using
     * <code>CREATE INDEX … INCLUDE (…)</code>, or an empty list, if this
     * index doesn't include any non-key fields.
     */
    @NotNull
    List<Field<?>> getInclude();

    /**
     * The condition of a filtered / partial index, or <code>null</code>, if
     * this is an ordinary index.
     */
    @Nullable
    Condition getWhere();

    /**
     * Whether this is a <code>UNIQUE</code> index.
     */
    boolean getUnique();

    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    /**
     * Experimental query object model accessor method, see also {@link QOM}.
     * Subject to change in future jOOQ versions, use at your own risk.
     */
    @Experimental
    @Nullable Table<?> $table();
}
