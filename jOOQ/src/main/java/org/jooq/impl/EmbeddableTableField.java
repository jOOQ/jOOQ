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

import static org.jooq.impl.AbstractRowAsField.acceptMultisetContent;
import static org.jooq.impl.AbstractRowAsField.forceMultisetContent;
import static org.jooq.impl.AbstractRowAsField.forceRowContent;
import static org.jooq.impl.QueryPartListView.wrap;
import static org.jooq.impl.Tools.BooleanDataKey.DATA_LIST_ALREADY_INDENTED;

import org.jooq.Context;
import org.jooq.EmbeddableRecord;
import org.jooq.Field;
import org.jooq.Name;
import org.jooq.Record;
import org.jooq.RenderContext;
import org.jooq.Row;
import org.jooq.Table;
import org.jooq.TableField;
import org.jooq.impl.QOM.UNotYetImplemented;

/**
 * @author Lukas Eder
 */
final class EmbeddableTableField<R extends Record, E extends EmbeddableRecord<E>>
extends
    AbstractField<E>
implements
    TableField<R, E>,
    ComplexCheckQueryPart,
    UNotYetImplemented
{

    final Class<E>            recordType;
    final boolean             replacesFields;
    final Table<R>            table;
    /**
     * @deprecated - [#11058] - 3.14.5 - This will be removed in the future.
     */
    @Deprecated
    final TableField<R, ?>[]  fields;


    EmbeddableTableField(Name name, Class<E> recordType, boolean replacesFields, Table<R> table, TableField<R, ?>[] fields) {
        super(name, new RecordDataType<>(Tools.row0(fields), recordType, name.last()));

        this.recordType = recordType;
        this.replacesFields = replacesFields;
        this.table = table;
        this.fields = fields;





    }

    // -------------------------------------------------------------------------
    // TableField API
    // -------------------------------------------------------------------------

    @Override
    public final void accept(Context<?> ctx) {

        // TODO [#12021] [#12706] ROW must consistently follow MULTISET emulation
        // [#12237] If a RowField is nested somewhere in MULTISET, we must apply
        //          the MULTISET emulation as well, here
        if (forceMultisetContent(ctx, () -> toRow().size() > 1))
            acceptMultisetContent(ctx, toRow(), this, this::acceptRow);
        else if (forceRowContent(ctx))
            acceptRow(ctx);
        else
            acceptDefault(ctx);
    }

    @Override
    public final boolean isComplex(Context<?> ctx) {

        // [#21018] The nested list must be indented even if it's the only element of the parent list
        return toRow().size() > 1
            && !forceMultisetContent(ctx, () -> true)
            && !forceRowContent(ctx);
    }

    private final void acceptRow(Context<?> ctx) {
        ctx.visit(toRow().rf());
    }

    private final AbstractRow<?> toRow() {
        return ((AbstractRow<?>) getDataType().getRow());
    }

    private final void acceptDefault(Context<?> ctx) {
        ctx.data(DATA_LIST_ALREADY_INDENTED, true, c -> c.visit(wrap(toRow().fields())));
    }

    @Override
    public final Table<R> getTable() {
        return table;
    }

    @Override
    int projectionSize() {
        int result = 0;

        for (Field<?> field : toRow().fields.fields)
            result += ((AbstractField<?>) field).projectionSize();

        return result;
    }

    // -------------------------------------------------------------------------
    // The Object API
    // -------------------------------------------------------------------------

    @Override
    String toString0(RenderContext ctx) {
        return ctx.visit(toRow()).render();
    }
}
