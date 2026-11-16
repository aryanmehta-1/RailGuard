package dao;

import exception.RailGuardException;
import java.util.List;
import java.util.function.Predicate;

/**
 * Generic persistence contract for RailGuard entities.
 */
public interface Repository<T> {

    List<T> findAll();

    T findById(String id);

    void save(T entity) throws RailGuardException;

    boolean delete(String id) throws RailGuardException;

    List<T> findWhere(Predicate<? super T> filter);

    void saveAll() throws RailGuardException;

    void reload() throws RailGuardException;

    String getFileName();
}
