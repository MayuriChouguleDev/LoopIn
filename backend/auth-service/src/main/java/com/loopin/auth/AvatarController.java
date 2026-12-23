package com.loopin.auth;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController @RequestMapping("/api/v1/auth/avatar")
class AvatarController {
  private final JdbcTemplate db;
  AvatarController(JdbcTemplate db){this.db=db;}
  @GetMapping
  Map<String,String> get(@AuthenticationPrincipal Jwt jwt){
    byte[] bytes=db.queryForObject("select avatar_png from core.users where id=?",byte[].class,UUID.fromString(jwt.getSubject()));
    return Map.of("image",bytes==null?"":"data:image/png;base64,"+Base64.getEncoder().encodeToString(bytes));
  }
  @PostMapping @ResponseStatus(NO_CONTENT)
  void save(@AuthenticationPrincipal Jwt jwt,@RequestParam MultipartFile image) {
    var bad=new ResponseStatusException(BAD_REQUEST,"Choose a PNG or JPEG, up to 1 MB and 2048 pixels per side");
    if(image.isEmpty()||image.getSize()>1048576)throw bad;
    try(var input=ImageIO.createImageInputStream(image.getInputStream())){
      var readers=ImageIO.getImageReaders(input);
      if(!readers.hasNext())throw bad;
      var reader=readers.next();
      try{
        reader.setInput(input);
        if(!Set.of("png","jpeg").contains(reader.getFormatName().toLowerCase(Locale.ROOT))
            ||reader.getWidth(0)>2048||reader.getHeight(0)>2048)throw bad;
        var original=reader.read(0);
        var square=new BufferedImage(160,160,BufferedImage.TYPE_INT_ARGB);
        var graphics=square.createGraphics();
        graphics.drawImage(original,0,0,160,160,null);
        graphics.dispose();
        var output=new ByteArrayOutputStream();
        ImageIO.write(square,"png",output);
        db.update("update core.users set avatar_png=? where id=?",output.toByteArray(),UUID.fromString(jwt.getSubject()));
      }finally{reader.dispose();}
    }catch(IOException e){throw bad;}
  }
}