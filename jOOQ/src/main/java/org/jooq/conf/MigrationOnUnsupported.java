
package org.jooq.conf;

import jakarta.xml.bind.annotation.XmlEnum;
import jakarta.xml.bind.annotation.XmlType;


/**
 * <p>Java class for MigrationOnUnsupported.
 * 
 * <p>The following schema fragment specifies the expected content contained within this class.
 * <pre>
 * &lt;simpleType name="MigrationOnUnsupported"&gt;
 *   &lt;restriction base="{http://www.w3.org/2001/XMLSchema}string"&gt;
 *     &lt;enumeration value="FAIL"/&gt;
 *     &lt;enumeration value="LOG"/&gt;
 *     &lt;enumeration value="IGNORE"/&gt;
 *   &lt;/restriction&gt;
 * &lt;/simpleType&gt;
 * </pre>
 * 
 */
@XmlType(name = "MigrationOnUnsupported")
@XmlEnum
public enum MigrationOnUnsupported {

    FAIL,
    LOG,
    IGNORE;

    public String value() {
        return name();
    }

    public static MigrationOnUnsupported fromValue(String v) {
        return valueOf(v);
    }

}
