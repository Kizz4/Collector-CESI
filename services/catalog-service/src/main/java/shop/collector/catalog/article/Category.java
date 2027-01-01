package shop.collector.catalog.article;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "category")
public class Category {

    @Id
    private String code;
    @Column(name = "label")
    private String label;

    protected Category() {
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }
}
