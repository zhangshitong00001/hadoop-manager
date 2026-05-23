package com.hadoop.manager.controller;

import com.hadoop.manager.util.ApiResponse;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.*;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

/**
 * 滑块验证码
 * 1. 生成带随机缺口的背景图 + 对应拼图块
 * 2. 前端拖动滑块填补缺口
 * 3. 服务端验证位置偏差
 */
@Slf4j
@RestController
@RequestMapping("/api/captcha")
public class CaptchaController {

    @Autowired(required = false)
    private StringRedisTemplate redis;

    private static final int W = 320, H = 180;
    private static final int S = 40;       // 拼图块大小
    private static final int R = 6;        // 拼图块圆角
    private static final int OFFSET = 8;   // 允许偏差（含前后端坐标缩放舍入误差）

    @GetMapping("/generate")
    public ApiResponse<CaptchaData> generate() {
        SecureRandom rand = new SecureRandom();
        int gapX = 25 + rand.nextInt(W - S - 50);  // X方向缺口位置
        int gapY = 20 + rand.nextInt(H - S - 40);  // Y方向缺口位置（重要：固定Y，前端滑块也固定在同一Y）

        // 1. 创建背景图
        BufferedImage bg = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = bg.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // 随机渐变底色
        Color[] colors = {
            new Color(64, 158, 255), new Color(103, 194, 58),
            new Color(230, 162, 60), new Color(245, 108, 108),
            new Color(144, 147, 153), new Color(80, 120, 200)
        };
        Color c1 = colors[rand.nextInt(colors.length)];
        Color c2 = colors[rand.nextInt(colors.length)];
        g.setPaint(new GradientPaint(0, 0, c1, W, H, c2));
        g.fillRect(0, 0, W, H);

        // 随机干扰纹
        g.setColor(new Color(255, 255, 255, 30));
        for (int i = 0; i < 8; i++) {
            int x1 = rand.nextInt(W), y1 = rand.nextInt(H);
            int x2 = rand.nextInt(W), y2 = rand.nextInt(H);
            g.setStroke(new BasicStroke(1.5f));
            g.drawLine(x1, y1, x2, y2);
        }
        g.setColor(new Color(255, 255, 255, 20));
        for (int i = 0; i < 80; i++) {
            g.fillRect(rand.nextInt(W), rand.nextInt(H), 2, 2);
        }

        // 2. 先裁出拼图块（从背景图复制）
        BufferedImage slice = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        Graphics2D sg = slice.createGraphics();
        sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // 在拼图块上画圆形凸起效果
        int radius = S / 3;
        // 画圆角矩形拼图块（带凸起圆弧）
        sg.setClip(new java.awt.geom.RoundRectangle2D.Double(0, 0, S, S, R, R));
        // 添加一个半圆凸起在右侧
        sg.setClip(new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Double(0, 0, S, S, R, R)));
        sg.drawImage(bg, -gapX, -gapY, null);
        sg.setColor(new Color(255, 255, 255, 100));
        sg.setStroke(new BasicStroke(2f));
        sg.drawRoundRect(0, 0, S - 1, S - 1, R, R);
        sg.dispose();

        // 3. 在背景图上切除缺口（用白色填充缺口，显示下面拼图块的位置）
        g.setColor(new Color(200, 200, 200, 180));
        g.fillRoundRect(gapX, gapY, S, S, R, R);
        g.setColor(new Color(150, 150, 150, 120));
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0, new float[]{4,4}, 0));
        g.drawRoundRect(gapX, gapY, S, S, R, R);
        g.dispose();

        // 4. 转 Base64
        String bgB64 = toBase64(bg);
        String sliceB64 = toBase64(slice);

        // 5. 存 Redis
        String captchaId = "cap_" + System.currentTimeMillis() + "_" + rand.nextInt(9999);
        if (redis != null) {
            redis.opsForValue().set("captcha:" + captchaId, String.valueOf(gapX), 5, TimeUnit.MINUTES);
        }

        CaptchaData data = new CaptchaData();
        data.setCaptchaId(captchaId);
        data.setBackgroundImage("data:image/png;base64," + bgB64);
        data.setSliceImage("data:image/png;base64," + sliceB64);
        data.setSliceSize(S);
        data.setGapX(gapX);
        data.setGapY(gapY);
        return ApiResponse.success(data);
    }

    @PostMapping("/verify")
    public ApiResponse<VerifyResult> verify(@RequestBody VerifyRequest req) {
        if (redis == null) {
            return ApiResponse.success(new VerifyResult(true, "验证通过"));
        }
        String stored = redis.opsForValue().get("captcha:" + req.getCaptchaId());
        if (stored == null) {
            return ApiResponse.success(new VerifyResult(false, "验证码已过期"));
        }
        redis.delete("captcha:" + req.getCaptchaId());
        int correctX = Integer.parseInt(stored);
        boolean passed = Math.abs(req.getGapX() - correctX) <= OFFSET;
        return ApiResponse.success(new VerifyResult(passed, passed ? "验证通过" : "位置不匹配"));
    }

    private String toBase64(BufferedImage img) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            return Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (Exception e) {
            return "";
        }
    }

    @Data public static class CaptchaData {
        private String captchaId; private String backgroundImage;
        private String sliceImage; private int sliceSize;
        private int gapX; private int gapY;
    }
    @Data public static class VerifyRequest { private String captchaId; private int gapX; }
    @Data public static class VerifyResult { private final boolean success; private final String message; }
}
