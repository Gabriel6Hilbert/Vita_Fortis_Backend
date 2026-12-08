package VitaFortis.demo.v1.service;
import VitaFortis.demo.v1.entity.HomeVideo;
import VitaFortis.demo.v1.repository.HomeVideoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
@Service public class HomeVideoService {
 private static final Set<String> TYPES=Set.of("video/mp4","video/webm");
 private static final Pattern NAME=Pattern.compile("[a-f0-9-]{36}\\.(mp4|webm)");
 private final HomeVideoRepository repository;
 private final int maxBytes;
 public HomeVideoService(HomeVideoRepository repository,@Value("${vita-fortis.home.video-max-bytes:26214400}") int maxBytes){
  if(maxBytes<1024||maxBytes>52428800)throw new IllegalArgumentException("O limite de vídeo deve estar entre 1 KB e 50 MB");
  this.repository=repository;this.maxBytes=maxBytes;
 }
 public int maxBytes(){return maxBytes;}
 public Set<String> types(){return TYPES;}
 @Transactional public String salvar(MultipartFile file)throws IOException{
  if(file.isEmpty())throw new IllegalArgumentException("Selecione um vídeo MP4 ou WebM");
  if(file.getSize()>maxBytes)throw new IllegalArgumentException("O vídeo excede o limite de "+maxBytes/1048576+" MB");
  String type=file.getContentType();
  if(!TYPES.contains(type==null?"":type))throw new IllegalArgumentException("Use um vídeo MP4 ou WebM");
  String ext="video/mp4".equals(type)?".mp4":".webm";
  if(!Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT).endsWith(ext))throw new IllegalArgumentException("A extensão não corresponde ao tipo do vídeo");
  byte[] data;try(var input=file.getInputStream()){data=input.readNBytes(maxBytes+1);}
  if(data.length>maxBytes)throw new IllegalArgumentException("O vídeo excede o limite configurado");
  boolean mp4=data.length>=12&&new String(data,4,4,StandardCharsets.US_ASCII).equals("ftyp");
  boolean webm=data.length>=4&&(data[0]&255)==0x1a&&(data[1]&255)==0x45&&(data[2]&255)==0xdf&&(data[3]&255)==0xa3;
  if(!("video/mp4".equals(type)?mp4:webm))throw new IllegalArgumentException("O conteúdo não corresponde ao formato do vídeo");
  String name=UUID.randomUUID()+ext;repository.save(new HomeVideo(name,type,data));
  return "/uploads/home/videos/"+name;
 }
 @Transactional(readOnly=true) public Optional<HomeVideo> buscar(String name){return NAME.matcher(name).matches()?repository.findById(name):Optional.empty();}
}
