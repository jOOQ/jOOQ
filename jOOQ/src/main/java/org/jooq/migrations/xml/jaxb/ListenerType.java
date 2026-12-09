
package org.jooq.migrations.xml.jaxb;

import java.io.Serializable;
import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlType;
import org.jooq.util.jaxb.tools.XMLAppendable;
import org.jooq.util.jaxb.tools.XMLBuilder;


/**
 * A script that is executed on a {@link org.jooq.MigrationListener} event.
 * 
 * <p>Java class for ListenerType complex type.
 * 
 * <p>The following schema fragment specifies the expected content contained within this class.
 * 
 * <pre>
 * &lt;complexType name="ListenerType"&gt;
 *   &lt;complexContent&gt;
 *     &lt;restriction base="{http://www.w3.org/2001/XMLSchema}anyType"&gt;
 *       &lt;all&gt;
 *         &lt;element name="event" type="{http://www.w3.org/2001/XMLSchema}string"/&gt;
 *         &lt;element name="path" type="{http://www.w3.org/2001/XMLSchema}string"/&gt;
 *         &lt;element name="content" type="{http://www.w3.org/2001/XMLSchema}string" minOccurs="0"/&gt;
 *       &lt;/all&gt;
 *     &lt;/restriction&gt;
 *   &lt;/complexContent&gt;
 * &lt;/complexType&gt;
 * </pre>
 * 
 * 
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "ListenerType", propOrder = {

})
@SuppressWarnings({
    "all"
})
public class ListenerType implements Serializable, XMLAppendable
{

    private final static long serialVersionUID = 32000L;
    @XmlElement(required = true)
    protected String event;
    @XmlElement(required = true)
    protected String path;
    protected String content;

    /**
     * The {@link org.jooq.MigrationListener} event, e.g. <code>migrationStart</code>.
     * 
     */
    public String getEvent() {
        return event;
    }

    /**
     * The {@link org.jooq.MigrationListener} event, e.g. <code>migrationStart</code>.
     * 
     */
    public void setEvent(String value) {
        this.event = value;
    }

    /**
     * The path of the script, which defines the order of the scripts of an event.
     * 
     */
    public String getPath() {
        return path;
    }

    /**
     * The path of the script, which defines the order of the scripts of an event.
     * 
     */
    public void setPath(String value) {
        this.path = value;
    }

    /**
     * The SQL content of the script.
     * 
     */
    public String getContent() {
        return content;
    }

    /**
     * The SQL content of the script.
     * 
     */
    public void setContent(String value) {
        this.content = value;
    }

    /**
     * The {@link org.jooq.MigrationListener} event, e.g. <code>migrationStart</code>.
     * 
     */
    public ListenerType withEvent(String value) {
        setEvent(value);
        return this;
    }

    /**
     * The path of the script, which defines the order of the scripts of an event.
     * 
     */
    public ListenerType withPath(String value) {
        setPath(value);
        return this;
    }

    /**
     * The SQL content of the script.
     * 
     */
    public ListenerType withContent(String value) {
        setContent(value);
        return this;
    }

    @Override
    public final void appendTo(XMLBuilder builder) {
        builder.append("event", event);
        builder.append("path", path);
        builder.append("content", content);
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
        ListenerType other = ((ListenerType) that);
        if (event == null) {
            if (other.event!= null) {
                return false;
            }
        } else {
            if (!event.equals(other.event)) {
                return false;
            }
        }
        if (path == null) {
            if (other.path!= null) {
                return false;
            }
        } else {
            if (!path.equals(other.path)) {
                return false;
            }
        }
        if (content == null) {
            if (other.content!= null) {
                return false;
            }
        } else {
            if (!content.equals(other.content)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        final int prime = 31;
        int result = 1;
        result = ((prime*result)+((event == null)? 0 :event.hashCode()));
        result = ((prime*result)+((path == null)? 0 :path.hashCode()));
        result = ((prime*result)+((content == null)? 0 :content.hashCode()));
        return result;
    }

}
