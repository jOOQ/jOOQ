
package org.jooq.conf;

import jakarta.xml.bind.annotation.XmlEnum;
import jakarta.xml.bind.annotation.XmlType;


/**
 * <p>Java class for CompoundStatementEmulation.
 * 
 * <p>The following schema fragment specifies the expected content contained within this class.
 * <pre>
 * &lt;simpleType name="CompoundStatementEmulation"&gt;
 *   &lt;restriction base="{http://www.w3.org/2001/XMLSchema}string"&gt;
 *     &lt;enumeration value="DEFAULT"/&gt;
 *     &lt;enumeration value="NATIVE"/&gt;
 *     &lt;enumeration value="BLOCK"/&gt;
 *     &lt;enumeration value="BATCH"/&gt;
 *     &lt;enumeration value="STATEMENTS"/&gt;
 *   &lt;/restriction&gt;
 * &lt;/simpleType&gt;
 * </pre>
 * 
 */
@XmlType(name = "CompoundStatementEmulation")
@XmlEnum
public enum CompoundStatementEmulation {


    /**
     * Let jOOQ choose the most appropriate execution model for the dialect. This is currently <code>BLOCK</code> where anonymous procedural blocks are supported, or <code>STATEMENTS</code> otherwise.
     * 
     */
    DEFAULT,

    /**
     * Never emulate a single query using several statements. Generate native syntax irrespective of support, which may fail on the server.
     * 
     */
    NATIVE,

    /**
     * Wrap the statements in a single anonymous procedural block, producing a single JDBC statement, a single server round trip, and a single <code>ExecuteListener</code> lifecycle. Falls back to <code>STATEMENTS</code> if the dialect does not support anonymous procedural blocks.
     * 
     */
    BLOCK,

    /**
     * Execute the statements as a single static JDBC batch, producing a single server round trip.
     * 
     */
    BATCH,

    /**
     * Execute the statements as separate JDBC statements, producing one server round trip per statement.
     * 
     */
    STATEMENTS;

    public String value() {
        return name();
    }

    public static CompoundStatementEmulation fromValue(String v) {
        return valueOf(v);
    }

}
