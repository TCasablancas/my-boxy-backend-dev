package com.myboxydev.dev.repository;

import com.myboxydev.dev.model.SubcategoryModel;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface SubcategoryRepository extends JpaRepository<SubcategoryModel, UUID> {
    List<SubcategoryModel> findAllByOrderBySortOrderAsc();

    // Sugestões da busca: nomes distintos que contêm o termo, os que começam com ele primeiro.
    @Query("""
            SELECT e.name FROM SubcategoryModel e
            WHERE LOWER(e.name) LIKE :contains ESCAPE '!'
            GROUP BY e.name
            ORDER BY CASE WHEN LOWER(e.name) LIKE :prefix ESCAPE '!' THEN 0 ELSE 1 END, LOWER(e.name)
            """)
    List<String> findNameSuggestions(@Param("contains") String contains, @Param("prefix") String prefix, Limit limit);
}
