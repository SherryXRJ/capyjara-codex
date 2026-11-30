package com.capyjara.authorizationserver.authentication;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class CaptchaChallengeService {

    private static final String CAPTCHA_KEY_PREFIX = "as:login:captcha:";
    private static final int IMAGE_WIDTH = 180;
    private static final int IMAGE_HEIGHT = 64;
    private static final DefaultRedisScript<Long> CONSUME_SCRIPT = new DefaultRedisScript<>(
            "local answer = redis.call('GET', KEYS[1]); "
                    + "if not answer then return 0; end; "
                    + "redis.call('DEL', KEYS[1]); "
                    + "if answer == ARGV[1] then return 1; end; "
                    + "return -1",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final Duration timeToLive;
    private final SecureRandom secureRandom = new SecureRandom();

    public CaptchaChallengeService(
            StringRedisTemplate redisTemplate,
            @Value("${authorization-server.captcha.ttl:PT5M}") Duration timeToLive) {
        if (timeToLive.isZero() || timeToLive.isNegative()) {
            throw new IllegalArgumentException("CAPTCHA TTL must be greater than zero");
        }
        this.redisTemplate = redisTemplate;
        this.timeToLive = timeToLive;
    }

    public CaptchaChallenge createChallenge() {
        ArithmeticQuestion question = createQuestion(
                secureRandom.nextInt(9) + 1,
                secureRandom.nextInt(9) + 1,
                secureRandom.nextBoolean());
        String captchaId = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(
                CAPTCHA_KEY_PREFIX + captchaId, String.valueOf(question.answer()), timeToLive);

        return new CaptchaChallenge(
                captchaId,
                "data:image/png;base64," + Base64.getEncoder().encodeToString(renderPng(question.expression())));
    }

    static ArithmeticQuestion createQuestion(int firstOperand, int secondOperand, boolean addition) {
        if (!addition && firstOperand < secondOperand) {
            int operandSwap = firstOperand;
            firstOperand = secondOperand;
            secondOperand = operandSwap;
        }

        String operator = addition ? "+" : "−";
        int answer = addition ? firstOperand + secondOperand : firstOperand - secondOperand;
        String expression = firstOperand + " " + operator + " " + secondOperand + " = ?";
        return new ArithmeticQuestion(expression, answer);
    }

    public boolean consumeAnswer(String captchaId, String submittedAnswer) {
        if (captchaId == null) {
            return false;
        }
        try {
            UUID.fromString(captchaId);
        } catch (IllegalArgumentException exception) {
            return false;
        }
        String answer = submittedAnswer != null && submittedAnswer.trim().matches("\\d{1,3}")
                ? submittedAnswer.trim()
                : "!INVALID!";
        Long result = redisTemplate.execute(
                CONSUME_SCRIPT,
                List.of(CAPTCHA_KEY_PREFIX + captchaId),
                answer);
        return Long.valueOf(1).equals(result);
    }

    private byte[] renderPng(String question) {
        BufferedImage image = new BufferedImage(IMAGE_WIDTH, IMAGE_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(245, 248, 252));
            graphics.fillRect(0, 0, IMAGE_WIDTH, IMAGE_HEIGHT);
            drawNoise(graphics);

            graphics.setColor(new Color(32, 57, 84));
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
            AffineTransform originalTransform = graphics.getTransform();
            graphics.rotate((secureRandom.nextDouble() - 0.5) * 0.08, IMAGE_WIDTH / 2.0, IMAGE_HEIGHT / 2.0);
            graphics.drawString(question, 17, 41);
            graphics.setTransform(originalTransform);
            drawNoise(graphics);

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "png", output)) {
                throw new IllegalStateException("PNG image writer is unavailable");
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to render CAPTCHA image", exception);
        } finally {
            graphics.dispose();
        }
    }

    private void drawNoise(Graphics2D graphics) {
        graphics.setStroke(new BasicStroke(1.2f));
        for (int line = 0; line < 5; line++) {
            graphics.setColor(new Color(
                    135 + secureRandom.nextInt(70),
                    145 + secureRandom.nextInt(65),
                    160 + secureRandom.nextInt(60)));
            graphics.drawLine(
                    secureRandom.nextInt(IMAGE_WIDTH),
                    secureRandom.nextInt(IMAGE_HEIGHT),
                    secureRandom.nextInt(IMAGE_WIDTH),
                    secureRandom.nextInt(IMAGE_HEIGHT));
        }
    }

    public record CaptchaChallenge(String captchaId, String imageData) {}

    record ArithmeticQuestion(String expression, int answer) {}
}
