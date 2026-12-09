
package org.jooq.conf;

import java.io.Serializable;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlType;
import org.jooq.util.jaxb.tools.XMLAppendable;
import org.jooq.util.jaxb.tools.XMLBuilder;


/**
 * A property that is substituted for <code>${name}</code> placeholders in migration files.
 * 
 * 
 * 
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "MigrationProperty", propOrder = {

})
@SuppressWarnings({
    "all"
})
public class MigrationProperty
    extends SettingsBase
    implements Serializable, Cloneable, XMLAppendable
{

    private final static long serialVersionUID = 32200L;
    @XmlElement(required = true)
    protected String name;
    protected String value;

    /**
     * The name of the property.
     * 
     */
    public String getName() {
        return name;
    }

    /**
     * The name of the property.
     * 
     */
    public void setName(String value) {
        this.name = value;
    }

    /**
     * The value of the property.
     * 
     */
    public String getValue() {
        return value;
    }

    /**
     * The value of the property.
     * 
     */
    public void setValue(String value) {
        this.value = value;
    }

    /**
     * The name of the property.
     * 
     */
    public MigrationProperty withName(String value) {
        setName(value);
        return this;
    }

    /**
     * The value of the property.
     * 
     */
    public MigrationProperty withValue(String value) {
        setValue(value);
        return this;
    }

    @Override
    public final void appendTo(XMLBuilder builder) {
        builder.append("name", name);
        builder.append("value", value);
    }

    @Override
    public String toString() {
        XMLBuilder builder = XMLBuilder.nonFormatting();
        appendTo(builder);
        return builder.toString();
    }

    @Override
    public boolean equals(Object that) {
        if (this == that) {
            return true;
        }
        if (that == null) {
            return false;
        }
        if (getClass()!= that.getClass()) {
            return false;
        }
        MigrationProperty other = ((MigrationProperty) that);
        if (name == null) {
            if (other.name!= null) {
                return false;
            }
        } else {
            if (!name.equals(other.name)) {
                return false;
            }
        }
        if (value == null) {
            if (other.value!= null) {
                return false;
            }
        } else {
            if (!value.equals(other.value)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = 1;
        result = ((prime*result)+((name == null)? 0 :name.hashCode()));
        result = ((prime*result)+((value == null)? 0 :value.hashCode()));
        return result;
    }

}
