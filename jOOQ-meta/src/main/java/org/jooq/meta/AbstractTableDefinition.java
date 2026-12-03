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

package org.jooq.meta;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jooq.Record;
import org.jooq.Table;
import org.jooq.TableOptions;
import org.jooq.TableOptions.TableType;
import org.jooq.impl.DSL;
import org.jooq.impl.TableImpl;

/**
 * A base implementation for table definitions.
 *
 * @author Lukas Eder
 */
@SuppressWarnings("removal")
public abstract class AbstractTableDefinition
extends
    AbstractElementContainerDefinition<ColumnDefinition>
implements
    TableDefinition
{

    private List<ParameterDefinition>   parameters;
    private TableDefinition             parentTable;
    private final List<TableDefinition> childTables;
    private final TableType             tableType;
    private final SchemaDefinition      referencedSchema;
    private final String                referencedName;
    private TableDefinition             referencedTable;
    private Definition                  referencedTableOrUDT;

    public AbstractTableDefinition(SchemaDefinition schema, String name, String comment) {
        this(schema, name, comment, TableType.TABLE, null);
    }

    public AbstractTableDefinition(SchemaDefinition schema, String name, String comment, TableType tableType, String source) {
        this(schema, name, comment, tableType, source, null, null);
    }

    public AbstractTableDefinition(SchemaDefinition schema, String name, String comment, TableType tableType, String source, SchemaDefinition referencedSchema, String referencedName) {
        this(schema, name, comment, tableType, source, referencedSchema, referencedName, null);
    }

    /**
     * [#4055] Table-valued functions may be overloaded. The overload index is
     * picked up by the {@link Definition#getOverload()} based naming logic
     * of the code generator, just like for {@link RoutineDefinition}.
     */
    public AbstractTableDefinition(SchemaDefinition schema, String name, String comment, TableType tableType, String source, SchemaDefinition referencedSchema, String referencedName, String overload) {
        super(schema, null, name, comment, overload, source);

        this.parentTable = null;
        this.childTables = new ArrayList<>();
        this.tableType = tableType;
        this.referencedSchema = referencedSchema;
        this.referencedName = referencedName;
    }

    @Override
    public /* non-final */ boolean isSynthetic() {
        return false;
    }

    @Override
    public final List<EmbeddableDefinition> getEmbeddables() {
        return getDatabase().getEmbeddables(this);
    }

    @Override
    public final List<EmbeddableDefinition> getReferencedEmbeddables() {
        return getDatabase().getEmbeddablesByReferencingTable(this);
    }

    @Override
    public final UniqueKeyDefinition getPrimaryKey() {
        for (ColumnDefinition column : getColumns())
            if (column.getPrimaryKey() != null)
                return column.getPrimaryKey();

        return null;
    }

    @Override
    public final List<IndexDefinition> getIndexes() {
        return getDatabase().getIndexes(this);
    }

    @Override
    public final List<UniqueKeyDefinition> getUniqueKeys() {
        return getDatabase().getRelations().getUniqueKeys(this);
    }

    @Override
    public final UniqueKeyDefinition getUniqueKey(String name) {
        for (UniqueKeyDefinition uk : getUniqueKeys())
            if (uk.getInputName().equals(name))
                return uk;

        return null;
    }

    @Override
    public final List<UniqueKeyDefinition> getKeys() {
        return getDatabase().getRelations().getKeys(this);
    }

    @Override
    public final UniqueKeyDefinition getKey(String name) {
        for (UniqueKeyDefinition uk : getKeys())
            if (uk.getInputName().equals(name))
                return uk;

        return null;
    }

    @Override
    public final List<ForeignKeyDefinition> getForeignKeys() {
        return getDatabase().getRelations().getForeignKeys(this);
    }

    @Override
    public final List<ForeignKeyDefinition> getForeignKeys(TableDefinition referenced) {
        List<ForeignKeyDefinition> result = new ArrayList<>();

        for (ForeignKeyDefinition key : getForeignKeys())
            if (referenced.equals(key.getReferencedTable()))
                result.add(key);

        return result;
    }

    @Override
    public final List<InverseForeignKeyDefinition> getInverseForeignKeys() {
        List<InverseForeignKeyDefinition> result = new ArrayList<>();

        for (UniqueKeyDefinition uk : getKeys())
            for (ForeignKeyDefinition fk : uk.getForeignKeys())
                result.add(fk.getInverse());

        return getDatabase().sort(result);
    }

    @Override
    public final List<InverseForeignKeyDefinition> getInverseForeignKeys(TableDefinition referencing) {
        List<InverseForeignKeyDefinition> result = new ArrayList<>();

        for (InverseForeignKeyDefinition key : getInverseForeignKeys())
            if (referencing.equals(key.getReferencingTable()))
                result.add(key);

        return result;
    }

    @Override
    public final List<ManyToManyKeyDefinition> getManyToManyKeys() {
        List<ManyToManyKeyDefinition> result = new ArrayList<>();

        for (InverseForeignKeyDefinition k : getInverseForeignKeys()) {

            ukLoop:
            for (UniqueKeyDefinition uk : k.getReferencingTable().getKeys()) {
                if (!uk.getKeyColumns().containsAll(k.getReferencingColumns()))
                    continue ukLoop;

                Set<ColumnDefinition> ukc = new HashSet<>(uk.getKeyColumns());

                fkLoop:
                for (ForeignKeyDefinition fk : k.getReferencingTable().getForeignKeys()) {
                    if (!k.getForeignKey().equals(fk)) {
                        Set<ColumnDefinition> columns = new HashSet<>();
                        columns.addAll(k.getForeignKey().getKeyColumns());

                        // [#13639] The two FKs must not overlap
                        for (ColumnDefinition c : fk.getKeyColumns())
                            if (!columns.add(c))
                                continue fkLoop;

                        // [#13639] Require UK = FK1 + FK2
                        if (!columns.equals(ukc))
                            continue fkLoop;

                        result.add(new DefaultManyToManyKeyDefinition(k.getForeignKey(), uk, fk));
                    }
                }

                // [#20177] FK2 is a one-to-one relationship
                fkLoop:
                for (InverseForeignKeyDefinition fk : k.getReferencingTable().getInverseForeignKeys()) {
                    if (!fk.getForeignKey().isUnique())
                        continue fkLoop;

                    if (!k.getForeignKey().equals(fk.getForeignKey())) {
                        Set<ColumnDefinition> columns = new HashSet<>();
                        columns.addAll(k.getForeignKey().getKeyColumns());

                        // [#13639] The two FKs must not overlap
                        for (ColumnDefinition c : fk.getKeyColumns())
                            if (!columns.add(c))
                                continue fkLoop;

                        // [#13639] Require UK = FK1 + FK2
                        if (!columns.equals(ukc))
                            continue fkLoop;

                        result.add(new DefaultManyToManyKeyDefinition(k.getForeignKey(), uk, fk.getForeignKey()));
                    }
                }
            }
        }

        // [#20177] FK1 is a one-to-one relationship
        ukFkLoop:
        for (ForeignKeyDefinition k : getForeignKeys()) {
            if (!k.isUnique())
                continue ukFkLoop;

            ukLoop:
            for (UniqueKeyDefinition uk : k.getReferencedTable().getKeys()) {
                if (!uk.getKeyColumns().containsAll(k.getReferencedColumns()))
                    continue ukLoop;

                Set<ColumnDefinition> ukc = new HashSet<>(uk.getKeyColumns());

                fkLoop:
                for (ForeignKeyDefinition fk : k.getReferencedTable().getForeignKeys()) {
                    Set<ColumnDefinition> columns = new HashSet<>();
                    columns.addAll(k.getReferencedColumns());

                    // [#13639] The two FKs must not overlap
                    for (ColumnDefinition c : fk.getKeyColumns())
                        if (!columns.add(c))
                            continue fkLoop;

                    // [#13639] Require UK = FK1 + FK2
                    if (!columns.equals(ukc))
                        continue fkLoop;

                    result.add(new DefaultManyToManyKeyDefinition(k, uk, fk));
                }

                // [#20177] FK2 is a one-to-one relationship
            }
        }

        return getDatabase().sort(result);
    }

    @Override
    public final List<ManyToManyKeyDefinition> getManyToManyKeys(TableDefinition referencing) {
        List<ManyToManyKeyDefinition> result = new ArrayList<>();

        for (ManyToManyKeyDefinition key : getManyToManyKeys())
            if (referencing.equals(key.getParentTable2()))
                result.add(key);

        return result;
    }

    @Override
    public final List<CheckConstraintDefinition> getCheckConstraints() {
        return getDatabase().getRelations().getCheckConstraints(this);
    }

    @Override
    public final List<ConstraintDefinition> getConstraints() {
        return getDatabase().getRelations().getConstraints(this);
    }

    @Override
    public final ConstraintDefinition getConstraint(String name) {
        return getDatabase().getRelations().getConstraint(this, name);
    }










    @Override
    public final IdentityDefinition getIdentity() {
        for (ColumnDefinition column : getColumns())
            if (column.isIdentity())
                return new DefaultIdentityDefinition(column);

        return null;
    }

    public final void setParentTable(TableDefinition parentTable) {
        this.parentTable = parentTable;
    }

    @Override
    public final TableDefinition getParentTable() {
        return parentTable;
    }

    @Override
    public final List<TableDefinition> getChildTables() {
        return childTables;
    }

    @Override
    public final Table<Record> getTable() {
        return new TableImpl<>(getQualifiedNamePart(), null, null, null, DSL.comment(getComment()), getTableOptions());
    }

    @Override
    public final TableOptions getTableOptions() {
        if (isTableValuedFunction())
            return TableOptions.function(getSource());
        else if (isMaterializedView())
            return TableOptions.materializedView(getSource());
        else if (isView())
            return TableOptions.view(getSource());
        else if (isGlobalTemporary())
            return TableOptions.globalTemporaryTable();
        else if (isLocalTemporary())
            return TableOptions.localTemporaryTable();
        else if (isTemporary())
            return TableOptions.temporaryTable();
        else
            return TableOptions.table();
    }

    @Override
    public final List<ColumnDefinition> getColumns() {
        return getElements();
    }

    @Override
    public final List<ColumnDefinition> getColumnsIncludingHidden() {
        return getElementsIncludingHidden();
    }

    @Override
    public final ColumnDefinition getColumn(String columnName) {
        return getElement(columnName);
    }

    @Override
    public final ColumnDefinition getColumn(String columnName, boolean ignoreCase) {
        return getElement(columnName, ignoreCase);
    }

    @Override
    public final ColumnDefinition getColumn(int columnIndex) {
        return getElement(columnIndex);
    }

    @Override
    public final List<ParameterDefinition> getParameters() {
        if (parameters == null)
            parameters = getParameters0();

        return parameters;
    }

    @Override
    public final boolean isTemporary() {
        return tableType == TableType.TEMPORARY
            || isGlobalTemporary();
    }

    @Override
    public final boolean isGlobalTemporary() {
        return tableType == TableType.GLOBAL_TEMPORARY;
    }

    @Override
    public final boolean isLocalTemporary() {
        return tableType == TableType.LOCAL_TEMPORARY;
    }

    @Override
    public final boolean isView() {
        return tableType == TableType.VIEW;
    }

    @Override
    public final boolean isMaterializedView() {
        return tableType == TableType.MATERIALIZED_VIEW;
    }

    @Override
    public final boolean isTableValuedFunction() {
        return tableType == TableType.FUNCTION;
    }

    @Override
    public final TableDefinition getReferencedTable() {
        if (referencedTable == null) {
            if (referencedSchema != null)
                referencedTable = getDatabase().getTable(referencedSchema, referencedName);

            if (referencedTable == null)
                referencedTable = this;
        }

        return referencedTable;
    }

    @Override
    public final Definition getReferencedTableOrUDT() {
        if (referencedTableOrUDT == null) {
            if (referencedSchema != null)
                referencedTableOrUDT = getDatabase().getTable(referencedSchema, referencedName);

            if (referencedTableOrUDT == null)
                referencedTableOrUDT = getDatabase().getUDT(referencedSchema, referencedName);

            if (referencedTableOrUDT == null)
                referencedTableOrUDT = this;
        }

        return referencedTableOrUDT;
    }

    @Override
    protected List<ColumnDefinition> getElements0() throws SQLException {
        return null;
    }

    protected List<ParameterDefinition> getParameters0() {
        return Collections.emptyList();
    }
}
