package io.github.cellul4r.max_flow_racer.shared.presentation;

import java.security.Principal;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** Fills in {@link AccountId} from the login, whose name is the account's ID. */
public class AccountIdArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(AccountId.class);
    }

    @Override
    public Long resolveArgument(MethodParameter parameter, ModelAndViewContainer container, NativeWebRequest request,
            WebDataBinderFactory binders) {
        Principal login = request.getUserPrincipal();
        if (login == null) {
            throw new IllegalStateException("This URL is open, so there is no login to take the account from");
        }
        return Long.valueOf(login.getName());
    }
}
