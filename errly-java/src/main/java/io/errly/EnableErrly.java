package io.errly;

import org.springframework.context.annotation.Import;
import java.lang.annotation.*;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(ErrlyAutoConfiguration.class)
public @interface EnableErrly {
}
