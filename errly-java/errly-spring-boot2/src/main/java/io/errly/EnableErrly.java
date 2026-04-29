package io.errly;

import java.lang.annotation.*;
import org.springframework.context.annotation.Import;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import(ErrlySelector.class)
public @interface EnableErrly {
    ErrlyCapture[] value() default {ErrlyCapture.ASYNC, ErrlyCapture.SCHEDULED, ErrlyCapture.LOGGER, ErrlyCapture.EVENT_LISTENER, ErrlyCapture.MESSAGING};
}
