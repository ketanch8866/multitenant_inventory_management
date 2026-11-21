package com.lirmo.multitenate.shared.transaction;

import org.springframework.core.annotation.AliasFor;
import org.springframework.transaction.annotation.Transactional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A transaction on the master database, and never on the tenant one. A bare {@code @Transactional} would silently pick
 * whichever manager is {@code @Primary}, which is how data-plane code ended up in master transactions.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Transactional(transactionManager = TransactionManagers.MASTER)
public @interface ControlPlaneTransactional {

  @AliasFor(annotation = Transactional.class, attribute = "readOnly")
  boolean readOnly() default false;
}
