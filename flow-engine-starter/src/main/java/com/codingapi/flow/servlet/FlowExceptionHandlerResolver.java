package com.codingapi.flow.servlet;

import com.codingapi.flow.exception.FlowException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.json.MappingJackson2JsonView;

/**
 * 流程异常响应解析器：把 {@link FlowException} 的 errCode / errMessage 原样透传给调用方。
 * <p>
 * 背景（issue #335）：FlowException 继承 LocaleMessageException，但异常经过事务代理、
 * 仓储转换等调用链后可能被包装，落到通用兜底分支时变成 {@code system.err + errMessage=null}。
 * 本解析器沿 cause 链找到 FlowException，保证脚本缺失等可定位故障返回可读错误信息。
 * <p>
 * 非 FlowException 返回 {@code null}，交回 Spring / 宿主原有解析器处理，不改变既有行为。
 */
@Slf4j
public class FlowExceptionHandlerResolver implements HandlerExceptionResolver, Ordered {

    @Override
    public ModelAndView resolveException(HttpServletRequest request,
                                         HttpServletResponse response,
                                         Object handler,
                                         Exception exception) {
        FlowException flowException = findFlowException(exception);
        if (flowException == null) {
            return null;
        }
        String errMessage = flowException.getErrMessage() != null
                ? flowException.getErrMessage()
                : flowException.getMessage();
        MappingJackson2JsonView view = new MappingJackson2JsonView();
        ModelAndView modelAndView = new ModelAndView(view);
        modelAndView.addObject("success", false);
        modelAndView.addObject("errCode", flowException.getErrCode());
        modelAndView.addObject("errMessage", errMessage);
        log.warn("controller errCode:{} exception:{}", flowException.getErrCode(), errMessage);
        return modelAndView;
    }

    /**
     * 沿 cause 链查找流程异常（事务/仓储层可能包装原始异常）。
     */
    private FlowException findFlowException(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof FlowException flowException) {
                return flowException;
            }
            if (current.getCause() == current) {
                break;
            }
            current = current.getCause();
        }
        return null;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}