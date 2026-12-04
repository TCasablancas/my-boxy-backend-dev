package com.myboxydev.dev.repository;

import com.myboxydev.dev.model.CategoryModel;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<CategoryModel, UUID> {
    List<CategoryModel> findAllByOrderBySortOrderAsc();

    @Query("""
            SELECT new com.myboxydev.dev.repository.NameIdSuggestion(e.id, e.name) FROM CategoryModel e
            WHERE function('f_unaccent' as String, LOWER(e.name)) LIKE function('f_unaccent' as String, LOWER(:contains)) ESCAPE '!'
            GROUP BY e.id, e.name
            ORDER BY CASE WHEN function('f_unaccent' as String, LOWER(e.name)) LIKE function('f_unaccent' as String, LOWER(:prefix)) ESCAPE '!' THEN 0 ELSE 1 END,
                     function('f_unaccent' as String, LOWER(e.name))
            """)
    List<NameIdSuggestion> findNameSuggestions(@Param("contains") String contains, @Param("prefix") String prefix, Limit limit);
}
