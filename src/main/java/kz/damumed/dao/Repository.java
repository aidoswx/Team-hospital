package kz.damumed.dao;

import java.util.*;
import kz.damumed.model.Identifiable;

public interface Repository<T extends Identifiable> {
  Optional<T> findById(long id);

  List<T> findAll();
}
