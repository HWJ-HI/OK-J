package com.okj.tracker.web;

import com.okj.tracker.model.entity.User;
import jakarta.servlet.http.HttpSession;

public final class SessionKeys {

    public static final String CURRENT_USER = "currentUser";

    private SessionKeys() {}

    public static User requireUser(HttpSession session) {
        User user = (User) session.getAttribute(CURRENT_USER);
        if (user == null) {
            throw new UnauthorizedException("请先登录");
        }
        return user;
    }
}
