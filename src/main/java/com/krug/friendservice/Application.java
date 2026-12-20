package com.krug.friendservice;

import com.krug.friendservice.config.ApplicationConfig;
import com.krug.friendservice.controller.Documentation;
import com.krug.friendservice.controller.FriendController;
import com.krug.friendservice.controller.FriendRequestController;
import com.krug.friendservice.controller.ReferralController;
import com.krug.friendservice.controller.ReferralsController;
import com.krug.friendservice.controller.UserController;
import com.krug.friendservice.exception.GlobalExceptionHandler;
import com.krug.friendservice.model.entity.FriendRequest;
import com.krug.friendservice.model.entity.Friendship;
import com.krug.friendservice.model.entity.User;
import com.krug.friendservice.model.entity.Referral;
import com.krug.friendservice.repository.FriendRequestRepository;
import com.krug.friendservice.repository.FriendshipRepository;
import com.krug.friendservice.repository.UserRepository;
import com.krug.friendservice.repository.ReferralRepository;
import com.krug.friendservice.security.JwtAuthentication;
import com.krug.friendservice.service.AcceptFriendRequestService;
import com.krug.friendservice.service.CancelFriendRequestService;
import com.krug.friendservice.service.DeleteFriendService;
import com.krug.friendservice.service.GetFriendsService;
import com.krug.friendservice.service.GetIncomingFriendRequestsService;
import com.krug.friendservice.service.GetOutgoingFriendRequestsService;
import com.krug.friendservice.service.GetReferralCodeService;
import com.krug.friendservice.service.GetReferralsService;
import com.krug.friendservice.service.RegisterUserService;
import com.krug.friendservice.service.ReferralCodeGenerator;
import com.krug.friendservice.service.RejectFriendRequestService;
import com.krug.friendservice.service.SendFriendRequestService;
import com.sun.net.httpserver.HttpServer;
import org.glassfish.jersey.jdkhttp.JdkHttpServerFactory;
import org.glassfish.jersey.server.ResourceConfig;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;

import java.net.URI;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Application {

    private Application() {}

    public static void main(String[] args) throws Exception {
        ApplicationConfig config = ApplicationConfig.load();
        JwtAuthentication authentication = JwtAuthentication.create(config);
        SessionFactory sessions = new Configuration()
                .addAnnotatedClass(User.class)
                .addAnnotatedClass(Referral.class)
                .addAnnotatedClass(FriendRequest.class)
                .addAnnotatedClass(Friendship.class)
                .setProperty("hibernate.connection.url", config.require("JDBC_URL", "datasources.default.url"))
                .setProperty("hibernate.connection.username", config.require("JDBC_USER", "datasources.default.username"))
                .setProperty("hibernate.connection.password", config.require("JDBC_PASSWORD", "datasources.default.password"))
                .setProperty("hibernate.hbm2ddl.auto", config.value("hibernate.hbm2ddl.auto", "none"))
                .setProperty("hibernate.connection.provider_class", "org.hibernate.hikaricp.internal.HikariCPConnectionProvider")
                .buildSessionFactory();

        try {
            ResourceConfig resources = resources(sessions, new UserRepository(sessions),
                    new FriendRequestRepository(), new FriendshipRepository(), authentication);
            URI uri = new URI("http", null, config.value("HTTP_HOST", config.value("server.host", "127.0.0.1")),
                    Integer.parseInt(config.value("HTTP_PORT", config.value("server.port", "8080"))),
                    "/", null, null);
            HttpServer server = JdkHttpServerFactory.createHttpServer(uri, resources, false);
            ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
            server.setExecutor(executor);
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                server.stop(1);
                executor.close();
                sessions.close();
            }, "friend-service-shutdown"));
        } catch (Exception exception) {
            sessions.close();
            throw exception;
        }
    }

    static ResourceConfig resources(SessionFactory sessions, UserRepository users,
                                    FriendRequestRepository friendRequests, FriendshipRepository friendships,
                                    JwtAuthentication authentication) {
        ReferralController referral = new ReferralController(new GetReferralCodeService(users));
        ReferralRepository referrals = new ReferralRepository();
        UserController registration = new UserController(
                new RegisterUserService(sessions, users, referrals, new ReferralCodeGenerator()));
        ReferralsController invited = new ReferralsController(new GetReferralsService(sessions, users, referrals));
        FriendRequestController friendRequest = new FriendRequestController(
                new SendFriendRequestService(sessions, users, friendRequests, friendships),
                new GetIncomingFriendRequestsService(sessions, users, friendRequests),
                new GetOutgoingFriendRequestsService(sessions, users, friendRequests),
                new AcceptFriendRequestService(sessions, users, friendRequests, friendships),
                new RejectFriendRequestService(sessions, users, friendRequests),
                new CancelFriendRequestService(sessions, users, friendRequests));
        FriendController friend = new FriendController(
                new GetFriendsService(sessions, users, friendships),
                new DeleteFriendService(sessions, users, friendships));

        ResourceConfig resources = new ResourceConfig(Documentation.class)
                .register(referral)
                .register(registration)
                .register(invited)
                .register(friendRequest)
                .register(friend)
                .register(authentication);
        GlobalExceptionHandler.register(resources);
        return resources;
    }
}
