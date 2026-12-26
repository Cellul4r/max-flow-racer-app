package io.github.cellul4r.max_flow_racer.shared.presentation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.swagger.v3.oas.annotations.Parameter;

/**
 * Marks a controller's {@code long} parameter as the account of the person who
 * is logged in, so a controller never reads or trusts an ID that the browser
 * typed. It works only at a URL that asks for a login. It isn't something
 * callers send, so the contract doesn't show it.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Parameter(hidden = true)
public @interface AccountId {
}
