package com.example.batch.core;

import org.springframework.beans.factory.support.BeanDefinitionOverrideException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.ConfigurationClassPostProcessor;

public final class BeanNameRules {

  private BeanNameRules() {
  }

  public static void assertNoDuplicateBeanNames(Class<?> configuration) {
    try (var context = new AnnotationConfigApplicationContext()) {
      context.setAllowBeanDefinitionOverriding(false);
      context.register(configuration);
      var processor = new ConfigurationClassPostProcessor();
      processor.setEnvironment(context.getEnvironment());
      processor.setResourceLoader(context);
      processor.postProcessBeanDefinitionRegistry(context);
    } catch (BeanDefinitionOverrideException ex) {
      throw new AssertionError("Bean name '" + ex.getBeanName() + "' is defined more than once in "
          + configuration.getSimpleName() + ". CommandLineJobOperator would silently keep only the last one."
          + " Rename one of the beans.", ex);
    }
  }
}
