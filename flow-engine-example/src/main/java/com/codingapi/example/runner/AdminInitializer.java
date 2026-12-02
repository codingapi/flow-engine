package com.codingapi.example.runner;

import com.codingapi.example.entity.User;
import com.codingapi.example.repository.UserRepository;
import lombok.AllArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 内置管理员账号初始化。
 *
 * <p>必须早于其它依赖 admin 的数据初始化执行（例如 {@code IdentityDemoInitializer} 用它作为流程创建人），
 * 因此显式声明 {@link Order}；未声明时优先级最低，会在其它 Initializer 之后执行。
 */
@Service
@Order(10)
@AllArgsConstructor
public class AdminInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        User admin = userRepository.getUserByAccount(User.ADMIN_ACCOUNT);
        if (admin == null) {
            admin = User.admin(passwordEncoder);
            userRepository.save(admin);
        }
    }
}
