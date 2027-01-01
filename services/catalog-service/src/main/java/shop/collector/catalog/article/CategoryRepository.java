package shop.collector.catalog.article;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, String> {

    List<Category> findAllByOrderByLabelAsc();

    default Map<String, Category> byCode() {
        return findAll().stream().collect(Collectors.toMap(Category::getCode, Function.identity()));
    }
}
