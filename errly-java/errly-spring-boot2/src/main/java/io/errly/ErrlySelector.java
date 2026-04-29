package io.errly;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.ImportSelector;
import org.springframework.core.type.AnnotationMetadata;

public class ErrlySelector implements ImportSelector {

    @Override
    public String[] selectImports(AnnotationMetadata metadata) {
        List<String> imports = new ArrayList<>();
        imports.add(ErrlyAutoConfiguration.class.getName());

        Map<String, Object> attrs =
            metadata.getAnnotationAttributes(EnableErrly.class.getName());

        if (attrs != null) {
            for (Object val : (Object[]) attrs.get("value")) {
                ErrlyCapture capture = val instanceof ErrlyCapture
                    ? (ErrlyCapture) val
                    : ErrlyCapture.valueOf(val.toString());
                switch (capture) {
                    case ASYNC:
                        imports.add(ErrlyAsyncConfiguration.class.getName());
                        break;
                    case SCHEDULED:
                        imports.add(ErrlySchedulingConfiguration.class.getName());
                        break;
                    case LOGGER:
                        imports.add(ErrlyLogbackConfiguration.class.getName());
                        break;
                    case EVENT_LISTENER:
                        imports.add(ErrlyEventListenerConfiguration.class.getName());
                        break;
                    case MESSAGING:
                        imports.add(ErrlyMessagingConfiguration.class.getName());
                        break;
                }
            }
        }

        return imports.toArray(new String[0]);
    }
}
