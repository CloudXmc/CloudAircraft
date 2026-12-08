import com.cloudxmc.cloudaircraft.config.*;
import com.cloudxmc.cloudaircraft.flight.*;
import java.util.*;
import org.joml.Vector3f;
import org.joml.Matrix3f;
public class UpstreamPhysicsReference {
enum VehicleStat { ENGINE_SPEED,VERTICAL_SPEED,YAW_SPEED,PITCH_SPEED,PUSH_SPEED,BRAKE_FACTOR,ACCELERATION,DURABILITY,FIRE_RESISTANCE,FUEL,FRICTION,GLIDE_FACTOR,LIFT,ROLL_FACTOR,GROUND_PITCH,STABILIZER,WIND,MASS,HUD,DIALS,GROUND_FRICTION,WATER_FRICTION,LAVA_FRICTION,ROTATION_DECAY,HORIZONTAL_DECAY,VERTICAL_DECAY; String key(){return switch(this){case ENGINE_SPEED -> "engineSpeed";case VERTICAL_SPEED -> "verticalSpeed";case YAW_SPEED -> "yawSpeed";case PITCH_SPEED -> "pitchSpeed";case PUSH_SPEED -> "pushSpeed";case BRAKE_FACTOR -> "brakeFactor";case ACCELERATION -> "acceleration";case DURABILITY -> "durability";case FIRE_RESISTANCE -> "fireResistance";case FUEL -> "fuel";case FRICTION -> "friction";case GLIDE_FACTOR -> "glideFactor";case LIFT -> "lift";case ROLL_FACTOR -> "rollFactor";case GROUND_PITCH -> "groundPitch";case STABILIZER -> "stabilizer";case WIND -> "wind";case MASS -> "mass";case HUD -> "hud";case DIALS -> "dials";case GROUND_FRICTION -> "groundFriction";case WATER_FRICTION -> "waterFriction";case LAVA_FRICTION -> "lavaFriction";case ROTATION_DECAY -> "rotationDecay";case HORIZONTAL_DECAY -> "horizontalDecay";case VERTICAL_DECAY -> "verticalDecay";};}}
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


static class InterpolatedFloat {
    private float value;
    private float last;
    private float valueSmooth;
    private float lastSmooth;

    private float steps;

    public InterpolatedFloat(float steps) {
        this.steps = 1.0f / steps;
    }

    public InterpolatedFloat() {
        this(5.0f);
    }

    public void update(float n) {
        last = value;
        value = n;

        lastSmooth = valueSmooth;
        decay(n, steps);
    }

    public void decay(float towards, float decay) {
        valueSmooth = valueSmooth * (1.0f - decay) + towards * decay;
    }

    public void setSteps(float steps) {
        this.steps = 1.0f / steps;
    }

    public void reset(float value) {
        this.value = value;
        last = value;
        valueSmooth = value;
        lastSmooth = value;
    }

    public float get(float tickDelta) {
        return last + tickDelta * (value - last);
    }

    public float getSmooth(float tickDelta) {
        return lastSmooth + tickDelta * (valueSmooth - lastSmooth);
    }

    public float getSmooth() {
        return valueSmooth;
    }

    public float getValue() {
        return value;
    }

    public float getDiff() {
        return value - last;
    }
}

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
 boolean isInLava(){return env.lava();}boolean isInWater(){return env.submerged();}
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
protected float getGroundDecay() {
        return getProperties().get(VehicleStat.GROUND_FRICTION);
    }

protected float getWaterDecay() {
        return getProperties().get(VehicleStat.WATER_FRICTION);
    }

protected float getLavaDecay() {
        return getProperties().get(VehicleStat.LAVA_FRICTION);
    }

protected void applyFriction() {
        // Decay is the basic factor of friction, basically the density of the material slowing down the vehicle
        float decay = 1.0f - getProperties().get(VehicleStat.FRICTION);
        double gravity = getGravity();
        if (isInLava()) {
            gravity *= 0.125;
            decay = getLavaDecay();
        } else if (wasTouchingWater) {
            gravity *= 0.25;
            decay = getWaterDecay();
        } else if (onGround()) {
            if (isVehicle()) {
                decay = getGroundDecay();
            } else {
                decay = 0.75f;
            }
        }

        // Velocity decay
        Vec3 velocity = getDeltaMovement();
        float hd = getProperties().get(VehicleStat.HORIZONTAL_DECAY);
        float vd = getProperties().get(VehicleStat.VERTICAL_DECAY);
        setDeltaMovement(velocity.x * decay * hd, velocity.y * decay * vd - gravity, velocity.z * decay * hd);

        // Rotation decay
        float rf = decay * getProperties().get(VehicleStat.ROTATION_DECAY);
        pressingInterpolatedX.decay(0.0f, 1.0f - rf);
        pressingInterpolatedZ.decay(0.0f, 1.0f - rf);
    }
}
static class Aircraft extends Inventory {Aircraft(Setup s){super(s);}
protected void convertPower(Vec3 direction) {
        Vec3 velocity = getDeltaMovement();
        double drag = Math.abs(direction.dot(velocity.normalize()));
        setDeltaMovement(velocity.normalize()
                .lerp(direction, getLiftFactor(direction))
                .scale(velocity.length() * (drag * getProperties().get(VehicleStat.FRICTION) + (1.0 - getProperties().get(VehicleStat.FRICTION)))));
    }

protected float getLiftFactor(Vec3 direction) {
        return getProperties().get(VehicleStat.LIFT);
    }

protected double getGlideAcceleration(Vec3 direction, double heightDifference) {
        return heightDifference * getProperties().get(VehicleStat.GLIDE_FACTOR) * (1.0 - Math.abs(direction.y));
    }

protected float getGroundDecay() {
        float gravity = Math.clamp((float) getGravity() / 0.04f, 0.0f, 1.0f);
        float upgrade = Math.min(1.0f, getProperties().get(VehicleStat.ACCELERATION) * 0.5f);
        return (super.getGroundDecay() * gravity + (1.0f - gravity)) * (1.0f - upgrade) + upgrade;
    }

protected void updateController() {
        // left-right
        setYRot(getYRot() - getProperties().get(VehicleStat.YAW_SPEED) * pressingInterpolatedX.getSmooth());

        // forwards-backwards
        if (!onGround()) {
            setXRot(getXRot() + getProperties().get(VehicleStat.PITCH_SPEED) * pressingInterpolatedZ.getSmooth());
        }
        setXRot(getXRot() * (1.0f - getProperties().getAdditive(VehicleStat.STABILIZER)));
    }

protected void updateVelocity() {
        // get the direction
        Vector3f direction = getForwardDirection();

        // glide
        float diff = (float) (lastY - getY());
        if (lastY != 0.0 && getProperties().get(VehicleStat.GLIDE_FACTOR) > 0 && diff != 0.0) {
            setDeltaMovement(getDeltaMovement().add(toVec3d(direction).scale(getGlideAcceleration(toVec3d(direction), diff))));
        }
        lastY = (float) getY();

        // convert power
        convertPower(toVec3d(direction));

        // friction
        applyFriction();

        if (onGround()) {
            // Landing
            setXRot((getXRot() + getProperties().get(VehicleStat.GROUND_PITCH)) * 0.9f - getProperties().get(VehicleStat.GROUND_PITCH));
        } else if (!wasTouchingWater) {
            // Wind
            Vector3f effect = getWindEffect();
            setXRot(getXRot() + effect.x);
            setYRot(getYRot() + effect.z);

            float offsetStrength = 0.005f;
            setDeltaMovement(getDeltaMovement().add(effect.x * offsetStrength, 0.0f, effect.z * offsetStrength));
        }
    }

public float getWindStrength() {
        float sensitivity = getProperties().get(VehicleStat.WIND);
        float thundering = level().getRainLevel(0.0f);
        float raining = level().getThunderLevel(0.0f);
        float weather = (float) ((Config.getInstance().windClearWeather + getDeltaMovement().length()) + thundering * Config.getInstance().windThunderWeather + raining * Config.getInstance().windRainWeather);
        return weather * sensitivity;
    }

public Vector3f getWindEffect() {
        float wind = getWindStrength();
        float nx = (float) (Utils.cosNoise(tickCount / 20.0 / getProperties().get(VehicleStat.MASS)) * wind);
        float nz = (float) (Utils.cosNoise(tickCount / 21.0 / getProperties().get(VehicleStat.MASS)) * wind);
        return new Vector3f(nx, 0.0f, nz);
    }
}
static class Airplane extends Aircraft {Airplane(Setup s){super(s);}static final float ENGINE_THRUST_SCALE=1.25f,ENGINE_SPEED_TO_MAX_SPEED=500f;
protected double getGlideAcceleration(Vec3 direction, double heightDifference) {
        // The descent-speed bonus must not grow beyond the acceleration supplied by gravity.
        double limit = Math.max(0.0, getGravity()) * Math.abs(direction.y);
        return Mth.clamp(super.getGlideAcceleration(direction, heightDifference), -limit, limit);
    }

protected double getDefaultGravity() {
        Vec3 direction = toVec3d(getForwardDirection());
        double lift = getLiftEfficiency(direction, 1.0 - Math.abs(direction.y));
        return (1.0 - lift) * super.getDefaultGravity();
    }

protected float getLiftFactor(Vec3 direction) {
        return (float) (super.getLiftFactor(direction) * getLiftEfficiency(direction, 1.0));
    }

private double getLiftEfficiency(Vec3 direction, double speedFactor) {
        Vec3 velocity = getDeltaMovement();
        double forwardSpeed = Math.max(0.0, direction.dot(velocity));
        double alignment = Math.clamp(direction.dot(velocity.normalize()), 0.0, 1.0);
        return Math.min(1.0, forwardSpeed * getProperties().get(VehicleStat.LIFT) * 10.0 * speedFactor) * alignment;
    }

protected float getBrakeFactor() {
        return getProperties().get(VehicleStat.BRAKE_FACTOR);
    }

protected void updateController() {
        if (!isVehicle()) {
            return;
        }

        super.updateController();

        // engine control
        float throttle = level().isClientSide ? AircraftInput.throttle() : -1;
        float brake = Math.max(0, -movementY);
        // An idle controller must not reset a throttle set with the keyboard.
        if (throttle > 0 || throttle == 0 && previousThrottle > 0) {
            brake = AircraftInput.strength(KeyBindings.throttleDown);
            setEngineTarget(Math.max(0, throttle - brake));
        } else if (movementY != 0) {
            previousThrottle = 0;
            setEngineTarget(Math.clamp(getEngineTarget() + 0.1f * movementY, 0.0f, 1.0f));
        }
        if (throttle >= 0) {
            previousThrottle = throttle;
        }
        if (brake > 0) {
            setDeltaMovement(getDeltaMovement().scale(Mth.lerp(brake, 1.0f, getBrakeFactor())));
        }

        // get the direction
        Vector3f direction = getForwardDirection();

        // speed
        float engineSpeed = getProperties().get(VehicleStat.ENGINE_SPEED);
        float thrust = (float) (Math.pow(getEnginePower(), 2.0) * engineSpeed * ENGINE_THRUST_SCALE);
        float maxSpeed = engineSpeed * ENGINE_SPEED_TO_MAX_SPEED;
        if (maxSpeed > 0.0f) {
            double forwardSpeed = Math.max(0.0, getDeltaMovement().dot(toVec3d(direction))) * 20.0;
            thrust *= (float) Mth.clamp((1.0 - forwardSpeed / maxSpeed) / 0.25, 0.0, 1.0);
        }
        if (onGround()) {
            thrust *= 0.75f;
        }
        if (onGround() && getEngineTarget() < 1.0) {
            thrust = getProperties().get(VehicleStat.PUSH_SPEED) / (1.0f + (float) getDeltaMovement().length() * 5.0f) * pressingInterpolatedZ.getSmooth() * (1.0f - getEnginePower());
        }

        // accelerate
        setDeltaMovement(getDeltaMovement().add(toVec3d(direction.mul(thrust))));
    }
}
static class Rotor extends Aircraft {Rotor(Setup s){super(s);}
public Vector3f getForwardDirection() {
        return new Vector3f(
                Mth.sin(-getYRot() * ((float) Math.PI / 180)),
                0.0f,
                Mth.cos(getYRot() * ((float) Math.PI / 180))
        ).normalize();
    }

public Vector3f getRightDirection() {
        return new Vector3f(
                Mth.cos(-getYRot() * ((float) Math.PI / 180)),
                0.0f,
                Mth.sin(getYRot() * ((float) Math.PI / 180))
        ).normalize();
    }

protected void convertPower(Vec3 direction) {
        Vec3 velocity = getDeltaMovement().multiply(1.0f, 0.0f, 1.0f);
        double drag = Math.abs(direction.dot(velocity.normalize()));
        Vec3 newVelocity = velocity.normalize()
                .lerp(direction, getProperties().get(VehicleStat.LIFT))
                .scale(velocity.length() * (drag * getProperties().get(VehicleStat.FRICTION) + (1.0 - getProperties().get(VehicleStat.FRICTION))));
        setDeltaMovement(
                newVelocity.x,
                getDeltaMovement().y,
                newVelocity.z
        );
    }
}
static class Airship extends Rotor {Airship(Setup s){super(s);}
protected double getDefaultGravity() {
        return wasTouchingWater ? -0.04f : (1.0f - getEnginePower()) * super.getDefaultGravity();
    }

protected void updateController() {
        super.updateController();

        if (canTurnOnEngine(getControllingPassenger())) {
            setEngineTarget(1.0f);
        }

        // up and down
        setDeltaMovement(getDeltaMovement().add(0.0f, getEnginePower() * getProperties().get(VehicleStat.VERTICAL_SPEED) * pressingInterpolatedY.getSmooth(), 0.0f));

        // get pointing direction
        Vector3f direction = getForwardDirection();

        // accelerate
        float thrust = (float) (Math.pow(getEnginePower(), 5.0) * getProperties().get(VehicleStat.ENGINE_SPEED)) * pressingInterpolatedZ.getSmooth();
        Vector3f f = direction.mul(thrust);
        setDeltaMovement(getDeltaMovement().add(f.x, f.y, f.z));
    }
}
static class Quad extends Rotor {Quad(Setup s){super(s);}Object pilot;
protected double getDefaultGravity() {
        return wasTouchingWater ? -0.04f : (1.0f - getEnginePower()) * super.getDefaultGravity();
    }

protected void updateController() {
        if (canTurnOnEngine(getControllingPassenger())) {
            setEngineTarget(1.0f);
        }

        // forwards-backwards
        if (!onGround()) {
            setXRot(getXRot() + getProperties().get(VehicleStat.PITCH_SPEED) * pressingInterpolatedZ.getSmooth());
        }
        setXRot(getXRot() * (1.0f - getProperties().getAdditive(VehicleStat.STABILIZER)));

        // up and down
        setDeltaMovement(getDeltaMovement().add(0.0f, getEnginePower() * getProperties().get(VehicleStat.VERTICAL_SPEED) * pressingInterpolatedY.getSmooth(), 0.0f));

        // Rotate to pilot's head rotation
        Base pilot = env.pilot() ? this : null;
        if (pilot != null) {
            float diff = input.yaw() - getYRot();
            if (diff > 180.0f) {
                diff -= 360.0f;
            } else if (diff < -180.0f) {
                diff += 360.0f;
            }
            diff = diff * getProperties().get(VehicleStat.YAW_SPEED);
            if (Math.abs(diff) < 60f) {
                setYRot(getYRot() + diff);
            }
        }

        float thrust = (float) (Math.pow(getEnginePower(), 5.0) * getProperties().get(VehicleStat.ENGINE_SPEED));

        // left and right
        Vector3f direction = getRightDirection().mul(thrust * pressingInterpolatedX.getSmooth());
        setDeltaMovement(getDeltaMovement().add(direction.x, direction.y, direction.z));

        // forward and backward
        direction = getForwardDirection().mul(thrust * pressingInterpolatedZ.getSmooth());
        setDeltaMovement(getDeltaMovement().add(direction.x, direction.y, direction.z));
    }

protected void convertPower(Vec3 direction) {
        // Quadrocopters does not convert power
    }
}
static class Gyro extends Rotor {Gyro(Setup s){super(s);}
protected double getDefaultGravity() {
        return (1.0f - getEnginePower()) * super.getDefaultGravity();
    }

protected void updateController() {
        super.updateController();

        // launch that engine
        if (getEngineTarget() < 1.0f) {
            setEngineTarget(Math.max(0.0f, Math.min(1.0f, getEngineTarget() + pressingInterpolatedZ.getValue() * 0.05f - 0.035f)));

            if (getEngineTarget() == 1.0) {
                if (onGround()) {
                    setDeltaMovement(getDeltaMovement().add(0, 0.25f, 0));
                }
            }
        }

        // up and down
        float power = getEnginePower() * getProperties().get(VehicleStat.VERTICAL_SPEED) * pressingInterpolatedY.getSmooth();
        Vector3f f = getTopDirection().mul(power);
        setDeltaMovement(getDeltaMovement().add(f.x, f.y, f.z));

        // get direction
        Vector3f direction = getForwardDirection();

        // speed
        float sin = Mth.sin(getXRot() * ((float) Math.PI / 180));
        float thrust = (float) (Math.pow(getEnginePower(), 2.0) * getProperties().get(VehicleStat.ENGINE_SPEED)) * sin;
        if (onGround() && getEngineTarget() < 1.0) {
            thrust = getProperties().get(VehicleStat.PUSH_SPEED) / (1.0f + (float) getDeltaMovement().length() * 5.0f) * pressingInterpolatedZ.getSmooth() * (pressingInterpolatedZ.getSmooth() > 0.0 ? 1.0f : 0.5f) * getEnginePower();
        }

        // accelerate
        Vector3f f2 = direction.mul(thrust);
        setDeltaMovement(getDeltaMovement().add(f2.x, f2.y, f2.z));
    }
}
static class Hopper extends Airplane {Hopper(Setup s){super(s);}float getFluidHeight(){return (float)env.fluidHeight();}
protected double getDefaultGravity() {
        float fluid = getFluidHeight();
        return fluid > 0.0f ? -0.04 * fluid : super.getDefaultGravity();
    }

protected void updateVelocity() {
        super.updateVelocity();

        // Landing on water
        if (wasTouchingWater) {
            setXRot((getXRot() + getProperties().get(VehicleStat.GROUND_PITCH)) * 0.9f - getProperties().get(VehicleStat.GROUND_PITCH));
        }
    }
}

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
 float power=setup.s.enginePower()*(1-f)+b.target*(setup.e.submerged()&&!setup.p.id().equals("bamboo_hopper")?0.1f:1)*f;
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
   throw new AssertionError(id+" case "+n+" velocity="+vel+" angle="+angle+"\nactual="+actual+"\nexpected="+expected);
  count++;
 }
 System.out.println("Upstream extracted-method differential checks: "+count+" passed; max velocity error="+maxVelocity+"; max angle error="+maxAngle);
}
}
