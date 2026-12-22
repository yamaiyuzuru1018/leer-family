package demo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication @RestController @RequestMapping("/api")
public class FamilyApplication {
 private static final Map<String,List<String>> FIELDS=Map.of(
  "activity_types",List.of("name","description"),
  "regions",List.of("name","address","contact","phone"),
  "parent_activities",List.of("type_id","region_id","title","organizer","age_range","description","status"),
  "activity_schedules",List.of("activity_id","activity_on","start_time","location","quota","status"),
  "moments",List.of("activity_id","title","content","published_on","publisher"),
  "community_posts",List.of("author","title","content"),
  "comments",List.of("target_kind","target_id","author","content"),
  "recharges",List.of("user_name","amount","channel","status","recorded_on","reference_no")
 );
 private final JdbcTemplate db;
 public FamilyApplication(JdbcTemplate db){this.db=db;}
 public static void main(String[] args){SpringApplication.run(FamilyApplication.class,args);}
 @GetMapping("/{module}") List<Map<String,Object>> list(@PathVariable String module){fields(module);return db.queryForList("SELECT * FROM "+module+" ORDER BY id DESC");}
 @PostMapping("/{module}") @ResponseStatus(HttpStatus.CREATED) void create(@PathVariable String module,@RequestBody Map<String,Object> input){insert(module,input);}
 private void insert(String module,Map<String,Object> input){List<String> cols=fields(module);List<Object> vals=new ArrayList<>();for(String c:cols)vals.add(validate(c,input.get(c)));verifyTarget(module,input);String marks=String.join(",",Collections.nCopies(cols.size(),"?"));db.update("INSERT INTO "+module+" ("+String.join(",",cols)+") VALUES ("+marks+")",vals.toArray());}
 @PutMapping("/{module}/{id}") void edit(@PathVariable String module,@PathVariable long id,@RequestBody Map<String,Object> input){List<String> cols=fields(module);List<Object> vals=new ArrayList<>();for(String c:cols)vals.add(validate(c,input.get(c)));verifyTarget(module,input);vals.add(id);String set=String.join(",",cols.stream().map(c->c+"=?").toList());if(db.update("UPDATE "+module+" SET "+set+" WHERE id=?",vals.toArray())==0)throw error(HttpStatus.NOT_FOUND,"记录不存在");}
 @DeleteMapping("/{module}/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(@PathVariable String module,@PathVariable long id){fields(module);if(db.update("DELETE FROM "+module+" WHERE id=?",id)==0)throw error(HttpStatus.NOT_FOUND,"记录不存在");}
 private void verifyTarget(String module,Map<String,Object> input){if(module.equals("comments")){String kind=String.valueOf(input.get("target_kind"));String table=switch(kind){case "activity"->"parent_activities";case "moment"->"moments";case "post"->"community_posts";default->throw error(HttpStatus.BAD_REQUEST,"评论对象类型无效");};if(db.queryForList("SELECT id FROM "+table+" WHERE id=?",identifier(input.get("target_id"))).isEmpty())throw error(HttpStatus.BAD_REQUEST,"评论目标不存在");}}
 private List<String> fields(String module){List<String> f=FIELDS.get(module);if(f==null)throw error(HttpStatus.NOT_FOUND,"模块不存在");return f;}
 private Object validate(String c,Object v){if(c.endsWith("_on"))return date(v);if(c.endsWith("_id"))return identifier(v);if(c.equals("quota")){try{int n=Integer.parseInt(String.valueOf(v));if(n>0&&n<=10000)return n;}catch(NumberFormatException ignored){}throw error(HttpStatus.BAD_REQUEST,"活动名额须为正整数");}if(c.equals("amount")){try{BigDecimal n=new BigDecimal(String.valueOf(v));if(n.signum()>=0&&n.scale()<=2)return n;}catch(NumberFormatException ignored){}throw error(HttpStatus.BAD_REQUEST,"充值金额须为非负数且最多两位小数");}int max=switch(c){case "description","content"->2000;case "address","location"->200;case "title"->150;case "reference_no"->100;default->120;};if(v instanceof String s&&!s.isBlank()&&s.strip().length()<=max)return s.strip();throw error(HttpStatus.BAD_REQUEST,"必填文本为空或长度超限");}
 private long identifier(Object v){try{long n=Long.parseLong(String.valueOf(v));if(n>0)return n;}catch(NumberFormatException ignored){}throw error(HttpStatus.BAD_REQUEST,"请选择有效关联记录");}
 private LocalDate date(Object v){try{return LocalDate.parse(String.valueOf(v));}catch(DateTimeParseException e){throw error(HttpStatus.BAD_REQUEST,"日期格式无效");}}
 private ResponseStatusException error(HttpStatus s,String m){return new ResponseStatusException(s,m);}
 @ExceptionHandler(ResponseStatusException.class) ResponseEntity<Map<String,String>> problem(ResponseStatusException e){return ResponseEntity.status(e.getStatus()).body(Map.of("error",e.getReason()));}
 @ExceptionHandler(DataIntegrityViolationException.class) @ResponseStatus(HttpStatus.CONFLICT) Map<String,String> conflict(){return Map.of("error","关联信息不存在或数据库约束不满足");}
}
