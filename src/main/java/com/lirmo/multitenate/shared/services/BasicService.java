package com.lirmo.multitenate.shared.services;

import java.util.List;

public interface BasicService<I, O> {

  void create(I request);

  List<O> findAll();

  void update(final String id, final I request);

  O findById(final String id);

  void delete(final String id);
}
