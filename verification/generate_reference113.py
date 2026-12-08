"""抽取上游原方法体，生成独立数值对照器；不使用插件 FlightPhysics 的实现作为期望值。"""
from pathlib import Path
import re,json,hashlib
ROOT=Path(__file__).resolve().parents[2]
UP=ROOT/'work/aircraft-research/ImmersiveAircraft-1.21.1/common/src/main/java/immersive_aircraft'
OUT=ROOT/'work/aircraft-tests/fix113/parity';OUT.mkdir(parents=True,exist_ok=True)
extracted=[]
def method(file,name):
 text=(UP/file).read_text('utf-8')
 match=re.search(r'(?:public|protected|private) [^\n=;{}]+\b'+name+r'\([^\n]*\)\s*\{',text)
 assert match,(file,name)
 start=match.start();pos=text.index('{',start);level=1;end=pos+1
 while level:
  if text[end]=='{':level+=1
  elif text[end]=='}':level-=1
  end+=1
 result=text[start:end]
 extracted.append({'file':file,'method':name,'sha256':hashlib.sha256(result.encode()).hexdigest()})
 return result+'\n'
def methods(file,names):return '\n'.join(method('entity/'+file+'.java',n)for n in names)
stats=(UP/'item/upgrade/VehicleStat.java').read_text('utf-8')
names=re.findall(r'public static final VehicleStat ([A-Z_]+) = register\("([^"]+)"',stats)
stat_code='enum VehicleStat { '+','.join(a for a,b in names)+'; String key(){return switch(this){'+''.join('case '+a+' -> "'+b+'";' for a,b in names)+'};}}'
s='''import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.flight.*;
import java.util.*;
import org.joml.Vector3f;
import org.joml.Matrix3f;
public class UpstreamPhysicsReference {
'''+stat_code+'''
static final class Vec3 {
 final double x,y,z; Vec3(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
 Vec3 add(double x,double y,double z){return new Vec3(this.x+x,this.y+y,this.z+z);}
 Vec3 add(Vec3 v){return add(v.x,v.y,v.z);} Vec3 scale(double n){return new Vec3(x*n,y*n,z*n);}
 Vec3 multiply(double x,double y,double z){return new Vec3(this.x*x,this.y*y,this.z*z);}
 double dot(Vec3 v){return x*v.x+y*v.y+z*v.z;} double length(){return java.lang.Math.sqrt(dot(this));}
 Vec3 normalize(){double n=length();return n<1E-4?new Vec3(0,0,0):scale(1/n);}
 Vec3 lerp(Vec3 v,double n){return new Vec3(x+n*(v.x-x),y+n*(v.y-y),z+n*(v.z-z));}
}
static class Mth {
 static double clamp(double v,double a,double b){return java.lang.Math.clamp(v,a,b);}
 static float clamp(float v,float a,float b){return java.lang.Math.clamp(v,a,b);}
 static float lerp(float n,float a,float b){return a+n*(b-a);}
 static float sin(float v){return (float)java.lang.Math.sin(v);}
 static float cos(float v){return (float)java.lang.Math.cos(v);}
}
static class Utils { static double cosNoise(double time){double v=0;for(int j=0;j<5;j++){v+=java.lang.Math.cos(time);time*=1.3;}return v;} }
static class Config { float windClearWeather,windThunderWeather,windRainWeather;static Config value;static Config getInstance(){return value;} }
static class AircraftInput { static float throttle(){return -1;}static float strength(Object key){return 0;} }
static class KeyBindings {static Object throttleDown;}
static class Level {boolean isClientSide=false;FlightEnvironment e;float getRainLevel(float f){return e.rain();}float getThunderLevel(float f){return e.thunder();}}
'''
s+=method('util/InterpolatedFloat.java','update') if False else ''
interp=(UP/'util/InterpolatedFloat.java').read_text('utf-8').replace('package immersive_aircraft.util;','').replace('public class InterpolatedFloat','static class InterpolatedFloat')
s+=interp
s+='''
static class Base {
 AircraftProperties props; FlightEnvironment env; ControlInput input; FlightState initial;
 float yaw,pitch,roll,movementY;double lastY;float inWaterLevel;long tickCount;
 boolean wasTouchingWater;Vec3 velocity;Level level=new Level();float target;float previousThrottle;
 final InterpolatedFloat pressingInterpolatedX=new InterpolatedFloat(),pressingInterpolatedY=new InterpolatedFloat(),pressingInterpolatedZ=new InterpolatedFloat();
 Base(Setup setup){props=setup.p;env=setup.e;input=setup.i;initial=setup.s; yaw=initial.yaw();pitch=initial.pitch();roll=initial.roll();
 velocity=new Vec3(initial.vx(),initial.vertical(),initial.vz());target=(float)initial.throttle();
 pressingInterpolatedX.reset(initial.xInput());pressingInterpolatedY.reset(initial.yInput());pressingInterpolatedZ.reset(initial.zInput());
 pressingInterpolatedZ.value=initial.lastZ();movementY=env.pilot()?(input.up()?1:0)-(input.down()?1:0):0;
 wasTouchingWater=env.water();inWaterLevel=initial.waterLevel();lastY=100+env.heightLoss();tickCount=env.ticks();level.e=env;
 }
 class Props {float get(VehicleStat stat){return props.get(stat.key());}float getAdditive(VehicleStat stat){return get(stat);}}
 Props getProperties(){return new Props();} Level level(){return level;}boolean onGround(){return env.grounded();}boolean isVehicle(){return env.pilot();}
 boolean isInLava(){return env.lava();}boolean isInWater(){return env.water();}
 void setXRot(float f){pitch=f-(float)(java.lang.Math.floor((f+180f)/360f)*360f);}float getXRot(){return pitch;}
 void setYRot(float f){yaw=f;}float getYRot(){return yaw;}double getY(){return 100;}
 Vec3 getDeltaMovement(){return velocity;}void setDeltaMovement(Vec3 v){velocity=v;}void setDeltaMovement(double x,double y,double z){velocity=new Vec3(x,y,z);}
 Vec3 toVec3d(Vector3f v){return new Vec3(v.x,v.y,v.z);}
 Vector3f transformVector(float x,float y,float z){return new Matrix3f().rotateY((float)java.lang.Math.toRadians(-yaw)).rotateX((float)java.lang.Math.toRadians(pitch)).rotateZ((float)java.lang.Math.toRadians(roll)).transform(new Vector3f(x,y,z));}
 Vector3f getForwardDirection(){return transformVector(0,0,1);}Vector3f getTopDirection(){return transformVector(0,1,0);}
 Vector3f getRightDirection(){return transformVector(1,0,0);}
 float getEnginePower(){return (float)(initial.enginePower()*java.lang.Math.sqrt(env.utilization()));}
 float getEngineTarget(){return target;}void setEngineTarget(float f){if(env.utilization()>0||f==0)target=f;}
 double getDefaultGravity(){return 0.04f;} double getGravity(){return getDefaultGravity();}
 void updateController(){}void updateVelocity(){}
 Object getControllingPassenger(){return env.pilot()?this:null;}boolean canTurnOnEngine(Object o){return o!=null;}
}
static class Inventory extends Base {Inventory(Setup s){super(s);}
'''+methods('InventoryVehicleEntity',['getGroundDecay','getWaterDecay','getLavaDecay','applyFriction'])+'}\n'
s+='static class Aircraft extends Inventory {Aircraft(Setup s){super(s);}\n'
s+=methods('AircraftEntity',['convertPower','getLiftFactor','getGlideAcceleration','getGroundDecay','updateController','updateVelocity','getWindStrength','getWindEffect'])+'}\n'
s+='static class Airplane extends Aircraft {Airplane(Setup s){super(s);}static final float ENGINE_THRUST_SCALE=1.25f,ENGINE_SPEED_TO_MAX_SPEED=500f;\n'
s+=methods('AirplaneEntity',['getGlideAcceleration','getDefaultGravity','getLiftFactor','getLiftEfficiency','getBrakeFactor','updateController'])+'}\n'
s+='static class Rotor extends Aircraft {Rotor(Setup s){super(s);}\n'
s+=methods('Rotorcraft',['getForwardDirection','getRightDirection','convertPower'])+'}\n'
s+='static class Airship extends Rotor {Airship(Setup s){super(s);}\n'
s+=methods('AirshipEntity',['getDefaultGravity','updateController'])+'}\n'
s+='static class Quad extends Rotor {Quad(Setup s){super(s);}Object pilot;\n'
quad=methods('QuadrocopterEntity',['getDefaultGravity','updateController','convertPower'])
quad=quad.replace('Entity pilot = getControllingPassenger();','Base pilot = env.pilot() ? this : null;').replace('pilot.getYHeadRot()','input.yaw()')
s+=quad+'}\n'
s+='static class Gyro extends Rotor {Gyro(Setup s){super(s);}\n'
gyro=methods('GyrodyneEntity',['getDefaultGravity','updateController'])
gyro=re.sub(r'\s*updateEnginePowerTooltip\(\);','',gyro)
begin=gyro.index('                if (getControllingPassenger() instanceof Player player)')
end=gyro.index('                if (onGround())',begin)
gyro=gyro[:begin]+gyro[end:]
s+=gyro+'}\n'
s+='static class Hopper extends Airplane {Hopper(Setup s){super(s);}float getFluidHeight(){return (float)env.fluidHeight();}\n'
s+=methods('BambooHopperEntity',['getDefaultGravity','updateVelocity'])+'}\n'
s+='''
record Setup(AircraftProperties p,FlightState s,ControlInput i,FlightEnvironment e){}
static FlightState reference(Setup setup){
 Base b=switch(setup.p.id()){case "biplane" -> new Airplane(setup);case "bamboo_hopper"->new Hopper(setup);case "quadrocopter"->new Quad(setup);case "gyrodyne"->new Gyro(setup);default->new Airship(setup);};
 Config c=new Config();c.windClearWeather=setup.e.clearWind();c.windRainWeather=setup.e.rainWind();c.windThunderWeather=setup.e.thunderWind();Config.value=c;
 b.roll=setup.e.grounded()?b.roll*0.9f:-b.pressingInterpolatedX.getSmooth()*b.props.get("rollFactor")*(1-b.inWaterLevel);
 b.inWaterLevel=java.lang.Math.clamp(b.inWaterLevel+(setup.e.water()?0.05f:-0.05f),0,1);
 b.updateVelocity();
 if(setup.e.boostTicks()>0){Vector3f d=b.getForwardDirection();float thrust=0.05f*setup.e.boostTicks()/100f;b.velocity=b.velocity.add(b.toVec3d(d.mul(thrust)));}
 b.updateController();
 float rawX=setup.e.pilot()?(setup.i.left()?1:0)-(setup.i.right()?1:0):0;
 float rawZ=setup.e.pilot()?(setup.i.forward()?1:0)-(setup.i.backward()?1:0):0;
 b.pressingInterpolatedX.setSteps(setup.p.inputSteps());b.pressingInterpolatedY.setSteps(setup.p.inputSteps());b.pressingInterpolatedZ.setSteps(setup.p.inputSteps());
 b.pressingInterpolatedX.update(rawX);b.pressingInterpolatedY.update(b.movementY);b.pressingInterpolatedZ.update(rawZ);
 if(!setup.e.pilot())b.target=0;
 float f=setup.p.get("acceleration")/setup.p.engineSteps();
 float power=setup.s.enginePower()*(1-f)+b.target*(setup.e.water()&&!setup.p.id().equals("bamboo_hopper")?0.1f:1)*f;
 return new FlightState(b.velocity.x,setup.e.grounded()?java.lang.Math.max(0,b.velocity.y):b.velocity.y,b.velocity.z,b.yaw,b.pitch,b.target,power,b.pressingInterpolatedX.getSmooth(),b.pressingInterpolatedY.getSmooth(),b.pressingInterpolatedZ.getSmooth(),rawZ,b.roll,b.inWaterLevel);
}
public static void main(String[] args){
 OriginalAircraftRegistry registry=new OriginalAircraftRegistry();FlightPhysics physics=new FlightPhysics();Random random=new Random(112);
 double maxVelocity=0,maxAngle=0;int count=0;
 for(String id:List.of("biplane","bamboo_hopper","airship","cargo_airship","warship","gyrodyne","quadrocopter"))for(int n=0;n<1000;n++){
  var p=registry.properties(id,n%2==0?Map.of():Map.of("engine",1,"gyro",1,"propeller",1,"landing",1));
  var state=new FlightState(random.nextDouble()*1.6-.8,random.nextDouble()*.8-.4,random.nextDouble()*1.6-.8,random.nextFloat()*360-180,random.nextFloat()*120-60,random.nextDouble(),random.nextFloat(),random.nextFloat()*2-1,random.nextFloat()*2-1,random.nextFloat()*2-1,random.nextBoolean()?1:-1,random.nextFloat()*60-30,random.nextFloat());
  var input=new ControlInput(random.nextBoolean(),random.nextBoolean(),random.nextBoolean(),random.nextBoolean(),random.nextBoolean(),random.nextBoolean(),false,random.nextFloat()*360-180,random.nextFloat()*180-90,1);
  boolean water=n%7==0,ground=n%5==0;
  var env=new FlightEnvironment(n%13!=0,ground,water,n%23==0,water&&n%2==0,water?.4:0,random.nextDouble()*.3-.15,n%11==0?0:n%3==0?.75:1,n+1,n%17==0?50:0,0.4f,0.2f,1,3,3);
  var expected=reference(new Setup(p,state,input,env));var actual=physics.step(p,state,input,env);
  double vel=java.lang.Math.max(java.lang.Math.abs(actual.vx()-expected.vx()),java.lang.Math.max(java.lang.Math.abs(actual.vertical()-expected.vertical()),java.lang.Math.abs(actual.vz()-expected.vz())));
  double angle=java.lang.Math.max(java.lang.Math.abs(actual.pitch()-expected.pitch()),java.lang.Math.abs(actual.yaw()-expected.yaw()));
  maxVelocity=java.lang.Math.max(maxVelocity,vel);maxAngle=java.lang.Math.max(maxAngle,angle);
  if(vel>0.00001||angle>0.0001||java.lang.Math.abs(actual.throttle()-expected.throttle())>1E-6||java.lang.Math.abs(actual.enginePower()-expected.enginePower())>1E-6)
   throw new AssertionError(id+" case "+n+" velocity="+vel+" angle="+angle+"\\nactual="+actual+"\\nexpected="+expected);
  count++;
 }
 System.out.println("Upstream extracted-method differential checks: "+count+" passed; max velocity error="+maxVelocity+"; max angle error="+maxAngle);
}
}
'''
(OUT/'UpstreamPhysicsReference.java').write_text(s,encoding='utf-8')
(OUT/'extracted-methods.json').write_text(json.dumps(extracted,indent=2),encoding='utf-8')
print({'methods_extracted':len(extracted),'generated':str(OUT/'UpstreamPhysicsReference.java')})
