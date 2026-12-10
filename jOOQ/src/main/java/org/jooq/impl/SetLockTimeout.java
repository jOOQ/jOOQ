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

import static org.jooq.impl.DSL.*;
import static org.jooq.impl.Internal.*;
import static org.jooq.impl.Keywords.*;
import static org.jooq.impl.Names.*;
import static org.jooq.impl.SQLDataType.*;
import static org.jooq.impl.Tools.*;
import static org.jooq.impl.Tools.BooleanDataKey.*;
import static org.jooq.impl.Tools.ExtendedDataKey.*;
import static org.jooq.impl.Tools.SimpleDataKey.*;
import static org.jooq.SQLDialect.*;

import org.jooq.*;
import org.jooq.Function1;
import org.jooq.Record;
import org.jooq.conf.ParamType;
import org.jooq.tools.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;



/**
 * The <code>SET LOCK TIMEOUT</code> statement.
 */
@SuppressWarnings({ "unused" })
final class SetLockTimeout
extends
    AbstractDDLQuery
implements
    QOM.SetLockTimeout
{

    final int lockTimeout;

    SetLockTimeout(
        Configuration configuration,
        int lockTimeout
    ) {
        super(configuration);

        this.lockTimeout = lockTimeout;
    }

    // -------------------------------------------------------------------------
    // XXX: QueryPart API
    // -------------------------------------------------------------------------



    /**
     * The maximum <code>lock_wait_timeout</code> in MySQL and MariaDB, in
     * seconds.
     */
    static final int MYSQL_MAX_SECONDS  = 31536000;

    /**
     * The maximum <code>DDL_LOCK_TIMEOUT</code> in Oracle, in seconds.
     */
    static final int ORACLE_MAX_SECONDS = 1000000;

    @Override
    public final void accept(Context<?> ctx) {
        switch (ctx.family()) {














            // lock_timeout is in milliseconds, where 0 waits indefinitely, so not waiting is
            // emulated with the shortest possible timeout
            case POSTGRES:
            case YUGABYTEDB:
                ctx.visit(K_SET).sql(' ').visit(K_LOCK_TIMEOUT).sql(" = ").sql(lockTimeout < 0 ? 0 : Math.max(1, lockTimeout));
                break;

            // lock_wait_timeout (metadata locks) and innodb_lock_wait_timeout (row locks) are in
            // seconds, with a minimum of 1
            case MARIADB:
            case MYSQL: {
                int seconds = lockTimeout < 0 ? MYSQL_MAX_SECONDS : Math.max(1, Math.min(MYSQL_MAX_SECONDS, seconds(lockTimeout)));

                ctx.visit(K_SET).sql(' ').visit(K_SESSION).sql(' ')
                   .visit(K_LOCK_WAIT_TIMEOUT).sql(" = ").sql(seconds).sql(", ")
                   .visit(K_INNODB_LOCK_WAIT_TIMEOUT).sql(" = ").sql(seconds);
                break;
            }

            // LOCK_TIMEOUT is in milliseconds, where 0 applies H2's default timeout, so not waiting
            // is emulated with the shortest possible timeout
            case H2:
                ctx.visit(K_SET).sql(' ').visit(K_LOCK_TIMEOUT).sql(' ').sql(lockTimeout < 0 ? Integer.MAX_VALUE : Math.max(1, lockTimeout));
                break;

            default:
                ctx.visit(K_SET).sql(' ').visit(K_LOCK_TIMEOUT).sql(' ').sql(lockTimeout < 0 ? -1 : lockTimeout);
                break;
        }
    }

    /**
     * Milliseconds rounded up to whole seconds.
     */
    private static final int seconds(int milliseconds) {
        return (int) ((milliseconds + 999L) / 1000L);
    }



    // -------------------------------------------------------------------------
    // XXX: Query Object Model
    // -------------------------------------------------------------------------

    @Override
    public final Integer $lockTimeout() {
        return lockTimeout;
    }

    @Override
    public final QOM.SetLockTimeout $lockTimeout(Integer newValue) {
        return $constructor().apply(newValue);
    }

    public final Function1<? super Integer, ? extends QOM.SetLockTimeout> $constructor() {
        return (a1) -> new SetLockTimeout(configuration(), a1);
    }





















}

