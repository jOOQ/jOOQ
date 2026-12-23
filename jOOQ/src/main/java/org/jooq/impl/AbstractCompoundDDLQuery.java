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

import org.jooq.Configuration;
import org.jooq.Context;
import org.jooq.Queries;

/**
 * [#9645] A DDL query that may need to be emulated using several statements
 * (compound statements) in some dialects.
 * <p>
 * Subclasses implement:
 * <ul>
 * <li>{@link #acceptNative(Context)} to render the query as a single
 * statement.</li>
 * <li><code>Query.compoundStatements(Configuration)</code> to produce the
 * compound statements, if they're required for a given
 * {@link Configuration}.</li>
 * </ul>
 * This class then takes care of rendering the compound statements according to
 * <code>Settings.emulateCompoundStatements</code>, and
 * {@link AbstractQuery#execute()} takes care of executing them.
 *
 * @author Lukas Eder
 */
abstract class AbstractCompoundDDLQuery extends AbstractDDLQuery {

    AbstractCompoundDDLQuery(Configuration configuration) {
        super(configuration);
    }

    /**
     * Render this query as a single statement, without using any compound
     * statements.
     */
    abstract void acceptNative(Context<?> ctx);

    @Override
    public final void accept(Context<?> ctx) {











        acceptNative(ctx);
    }
}
